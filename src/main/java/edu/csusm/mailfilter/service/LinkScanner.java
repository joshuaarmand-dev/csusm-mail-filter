package edu.csusm.mailfilter.service;

import edu.csusm.mailfilter.model.LinkScanResult;
import edu.csusm.mailfilter.store.CompaniesStore;
import edu.csusm.mailfilter.util.Domains;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

import java.net.IDN;
import java.net.URI;
import java.net.URLDecoder;

import java.nio.charset.StandardCharsets;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class LinkScanner {

    private static final Set<String> REDIRECTOR_BASES = Set.of(
            "bit.ly", "t.co", "tinyurl.com", "rb.gy", "lnkd.in", "goo.gl", "ow.ly", "buff.ly",
            "cutt.ly", "is.gd", "mailchi.mp", "mandrillapp.com", "list-manage.com",
            "l.facebook.com", "lm.facebook.com", "urldefense.proofpoint.com", "safelinks.protection.outlook.com"
    );

    private static final Set<String> RISKY_TLDS = Set.of(
            "xyz", "top", "click", "work", "link", "country", "ru", "su", "cn", "tk",
            "pw", "info", "club", "rest", "surf", "zip", "mov"
    );

    /**
     * Email marketing services that route every link through their own click
     * tracker. "www.store.com" pointing at one of these is normal, not a trick.
     */
    private static final Set<String> CLICK_TRACKERS = Set.of(
            "list-manage.com", "mailchi.mp", "mandrillapp.com", "sendgrid.net", "rs6.net",
            "constantcontact.com", "hubspotlinks.com", "hubspotemail.net", "hs-sites.com",
            "sparkpostmail.com", "mailgun.org", "awstrack.me", "mcusercontent.com", "exct.net",
            "createsend.com", "cmail19.com", "cmail20.com", "klclick.com", "klclick1.com",
            "klclick2.com", "klclick3.com", "ct.sendgrid.net", "mktomail.com", "mkt.com",
            "pardot.com", "salesforce.com", "eloqua.com", "en25.com", "substack.com",
            "beehiiv.com", "convertkit-mail.com", "ck.page", "linkedin.com", "lnkd.in",
            "safelinks.protection.outlook.com", "urldefense.com", "urldefense.proofpoint.com",
            "google.com"
    );

    /** Words in a link's path that suggest it asks for a password or account details. */
    private static final Pattern CREDENTIAL_WORDS = Pattern.compile(
            "(?i)(log-?in|sign-?in|sign-?on|password|passwd|verify-?account|verify-?identity|"
                    + "reset-?password|\\bsso\\b|webmail|wallet)");

    /** Link text that is itself a web address, such as "https://paypal.com/login" or "csusm.edu". */
    private static final Pattern URL_LIKE_TEXT = Pattern.compile(
            "(?i)^(?:https?://)?((?:[\\p{L}\\p{N}-]+\\.)+[\\p{L}]{2,})(?::\\d+)?(?:[/?#]\\S*)?$");

    /** Link text like "syllabus.pdf" is a file name, not a web address. */
    private static final Set<String> FILE_EXTENSIONS = Set.of(
            "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "csv", "rtf", "jpg", "jpeg",
            "png", "gif", "heic", "svg", "zip", "rar", "mp3", "mp4", "wav", "htm", "html", "ics", "pages",
            "key", "numbers", "md", "json", "xml"
    );

    private static final Pattern BARE_URL =
            Pattern.compile("(?i)\\b(?:https?://|www\\.)[^\\s<>\"']+");

    /** Scans links in an HTML body. Same as {@code scan(html, null, store)}. */
    public LinkScanResult scan(String html, CompaniesStore store) {
        return scan(html, null, store);
    }

    /**
     * Scans every link found in a message.
     *
     * @param html      the text/html body, or null. Links come from {@code <a href>}
     *                  tags and from URLs written out in the visible text.
     * @param plainText the text/plain body, or null. Links are found by pattern,
     *                  since plain text has no tags.
     */
    public LinkScanResult scan(String html, String plainText, CompaniesStore store) {
        Set<String> urls = new LinkedHashSet<>();

        // A LinkedHashSet so ten links to the same host give one reason, not ten.
        Set<String> reasons = new LinkedHashSet<>();
        Set<String> checked = new LinkedHashSet<>();

        if (html != null && !html.isBlank()) {
            Document doc = Jsoup.parse(html);

            for (Element linkElement : doc.select("a[href]")) {
                String href = linkElement.attr("href");
                urls.add(href);
                checkLinkText(linkElement.text(), href, reasons);
            }

            urls.addAll(findBareUrls(doc.text()));
        }

        if (plainText != null && !plainText.isBlank()) {
            urls.addAll(findBareUrls(plainText));
        }

        Set<String> trusted = trustedDomains(store);

        for (String url : urls) {
            checkUrl(url, store, trusted, reasons, checked);
        }

        return new LinkScanResult(!reasons.isEmpty(), new ArrayList<>(reasons), new ArrayList<>(checked));
    }

    private void checkUrl(String href, CompaniesStore store, Set<String> trusted,
                          Set<String> reasons, Set<String> checked) {
        String actualUrl = unwindSafeLinks(href);
        URI uri = safeUri(actualUrl);

        String host = (uri == null) ? null : hostOf(uri);

        if (host == null) {
            return;
        }

        checked.add(actualUrl);

        String asciiHost = toAscii(host);

        if (asciiHost == null) {
            reasons.add("Malformed link host: " + host);
            return;
        }

        if (asciiHost.contains("xn--")) {
            reasons.add("Punycode link: " + host);
        }

        host = asciiHost;

        if (matchesAny(host, REDIRECTOR_BASES)) {
            reasons.add("Redirector: " + host);
        }

        String tld = lastLabel(host);

        if (RISKY_TLDS.contains(tld)) {
            reasons.add("Risky TLD: ." + tld);
        }

        if (store != null && store.isBlockedByHost(host)) {
            reasons.add("Blocked link host: " + host);
        }

        if (Domains.isIpAddress(host)) {
            // Real organizations link to names, not raw server addresses.
            reasons.add("Link to a raw IP address: " + host);
        }

        if ("http".equalsIgnoreCase(uri.getScheme())) {
            String pathAndQuery = Optional.ofNullable(uri.getRawPath()).orElse("")
                    + "?" + Optional.ofNullable(uri.getRawQuery()).orElse("");

            if (CREDENTIAL_WORDS.matcher(pathAndQuery).find()) {
                reasons.add("Unencrypted (http://) login or account link: " + host);
            }
        }

        boolean allowedHost = store != null && store.isAllowedByHost(host);

        if (!allowedHost) {
            for (String domain : trusted) {
                if (Domains.isLookalike(host, domain)) {
                    reasons.add("Link domain imitates " + domain + ": " + host);
                    break;
                }
            }
        }
    }

    /**
     * Flags links whose visible text is a web address that differs from where
     * the link really goes, e.g. text "www.paypal.com" with href pointing to
     * evil.top. Readers trust the address they can see.
     */
    private void checkLinkText(String text, String href, Set<String> reasons) {
        if (text == null) {
            return;
        }

        Matcher shown = URL_LIKE_TEXT.matcher(text.trim());

        if (!shown.matches()) {
            return;
        }

        URI uri = safeUri(unwindSafeLinks(href));
        String actualHost = (uri == null) ? null : hostOf(uri);
        String shownHost = toAscii(shown.group(1).toLowerCase(Locale.ROOT));

        if (actualHost == null || shownHost == null || FILE_EXTENSIONS.contains(lastLabel(shownHost))) {
            return;
        }

        String actualAscii = toAscii(actualHost);

        if (actualAscii == null || Domains.sameBase(shownHost, actualAscii)) {
            return;
        }

        // Newsletters send every link through a click tracker; that alone is normal.
        if (matchesAny(actualAscii, CLICK_TRACKERS) || matchesAny(actualAscii, REDIRECTOR_BASES)) {
            return;
        }

        reasons.add("Link text shows " + Domains.baseDomain(shownHost)
                + " but goes to " + Domains.baseDomain(actualAscii));
    }

    /** csusm.edu plus everything on the user's allow list. */
    private static Set<String> trustedDomains(CompaniesStore store) {
        Set<String> trusted = new TreeSet<>();
        trusted.add(Domains.SCHOOL_DOMAIN);

        if (store != null) {
            trusted.addAll(store.allowedDomains());
        }

        return trusted;
    }

    /**
     * Finds URLs written out as text, such as "Visit https://bit.ly/x" or
     * "<www.example.com>". Trailing punctuation is trimmed, and "www." links
     * get an https:// prefix so they can be parsed.
     */
    static List<String> findBareUrls(String text) {
        List<String> found = new ArrayList<>();
        Matcher matcher = BARE_URL.matcher(text);

        while (matcher.find()) {
            String url = matcher.group().replaceAll("[.,;:!?)\\]'\"]+$", "");

            if (url.regionMatches(true, 0, "www.", 0, 4)) {
                url = "https://" + url;
            }

            found.add(url);
        }

        return found;
    }

    private String unwindSafeLinks(String href) {
        try {
            URI uri = new URI(href);
            String query = Optional.ofNullable(uri.getRawQuery()).orElse("");

            for (String part : query.split("&")) {
                int equalsIndex = part.indexOf('=');

                if (equalsIndex > 0 && part.substring(0, equalsIndex).equalsIgnoreCase("url")) {
                    return URLDecoder.decode(
                            part.substring(equalsIndex + 1),
                            StandardCharsets.UTF_8
                    );
                }
            }
        } catch (Exception ignored) {
        }

        return href;
    }

    private boolean matchesAny(String host, Set<String> bases) {
        for (String base : bases) {
            if (host.equals(base) || host.endsWith("." + base)) {
                return true;
            }
        }

        return false;
    }

    private String lastLabel(String host) {
        int dot = host.lastIndexOf('.');

        return dot >= 0
                ? host.substring(dot + 1)
                : host;
    }

    /**
     * Returns the lowercase host of a link, or null if it has none (mailto:, relative links).
     *
     * <p>{@link URI#getHost()} returns null for hosts containing non-ASCII letters
     * (such as a Cyrillic letter that looks like "a" in "apple.com") or underscores. Those are exactly the
     * lookalike hosts this scanner needs to see, so fall back to parsing the
     * authority by hand.</p>
     */
    static String hostOf(URI uri) {
        String host = uri.getHost();

        if (host == null) {
            String authority = uri.getAuthority();

            if (authority == null) {
                return null;
            }

            int at = authority.lastIndexOf('@');

            if (at >= 0) {
                authority = authority.substring(at + 1);
            }

            int colon = authority.lastIndexOf(':');

            if (colon >= 0 && authority.substring(colon + 1).matches("\\d*")) {
                authority = authority.substring(0, colon);
            }

            host = authority;
        }

        host = host.toLowerCase(Locale.ROOT);

        if (host.endsWith(".")) {
            host = host.substring(0, host.length() - 1);
        }

        return host.isEmpty() ? null : host;
    }

    /** ASCII (punycode) form of the host, or null if it is not a valid host name. */
    private static String toAscii(String host) {
        try {
            return IDN.toASCII(host).toLowerCase(Locale.ROOT);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private URI safeUri(String value) {
        try {
            return URI.create(value);
        } catch (Exception e) {
            return null;
        }
    }
}
