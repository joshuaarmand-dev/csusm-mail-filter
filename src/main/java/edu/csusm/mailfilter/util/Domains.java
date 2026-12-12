package edu.csusm.mailfilter.util;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/** Helpers for comparing domain names, shared by the sender and link checks. */
public final class Domains {

    /** The school's own domain. Always treated as trusted. */
    public static final String SCHOOL_DOMAIN = "csusm.edu";

    /** Free email providers. Anyone can create an address at these. */
    public static final Set<String> FREEMAIL = Set.of(
            "gmail.com", "googlemail.com", "yahoo.com", "ymail.com", "outlook.com", "hotmail.com",
            "live.com", "msn.com", "aol.com", "icloud.com", "me.com", "mac.com", "proton.me",
            "protonmail.com", "gmx.com", "gmx.net", "mail.com", "yandex.com", "zoho.com"
    );

    /**
     * Second-level labels used under country codes, e.g. "co" in example.co.uk.
     * Without this, every .co.uk site would look like the same domain.
     */
    private static final Set<String> SECOND_LEVEL = Set.of(
            "co", "com", "ac", "edu", "gov", "org", "net", "ne", "or", "go"
    );

    /**
     * Top-level domains that only vetted institutions can register. A lookalike
     * such as csusb.edu is a real school (Cal State San Bernardino), not a scam.
     */
    private static final Set<String> RESTRICTED_TLDS = Set.of("edu", "gov", "mil");

    private static final Pattern IPV4 = Pattern.compile("^\\d{1,3}(\\.\\d{1,3}){3}$");

    private Domains() {
    }

    /**
     * The registered domain a host belongs to: mail.csusm.edu becomes csusm.edu,
     * and shop.example.co.uk becomes example.co.uk. IP addresses are returned unchanged.
     */
    public static String baseDomain(String host) {
        if (host == null) {
            return "";
        }

        host = host.toLowerCase(Locale.ROOT);

        if (isIpAddress(host)) {
            return host;
        }

        String[] labels = host.split("\\.");

        if (labels.length <= 2) {
            return host;
        }

        String last = labels[labels.length - 1];
        String secondLast = labels[labels.length - 2];
        int keep = (last.length() == 2 && SECOND_LEVEL.contains(secondLast)) ? 3 : 2;

        return String.join(".", java.util.Arrays.copyOfRange(labels, labels.length - keep, labels.length));
    }

    public static boolean sameBase(String a, String b) {
        return !baseDomain(a).isEmpty() && baseDomain(a).equals(baseDomain(b));
    }

    /** True for 192.168.0.1 style hosts and bracketed IPv6 hosts like [::1]. */
    public static boolean isIpAddress(String host) {
        return host != null && (IPV4.matcher(host).matches() || host.startsWith("["));
    }

    public static boolean isFreemail(String domain) {
        return domain != null && FREEMAIL.contains(baseDomain(domain));
    }

    /** True when host is the domain itself or one of its subdomains. */
    public static boolean isSameOrSubdomain(String host, String domain) {
        if (host == null || domain == null || domain.isEmpty()) {
            return false;
        }

        host = host.toLowerCase(Locale.ROOT);
        domain = domain.toLowerCase(Locale.ROOT);

        return host.equals(domain) || host.endsWith("." + domain);
    }

    /**
     * Whether {@code host} looks like an imitation of {@code trusted}. Examples
     * for trusted = csusm.edu:
     * <ul>
     *     <li>cssum.com, csusm.co: one letter off, or a different ending</li>
     *     <li>csusrn.com: "rn" drawn to look like "m"</li>
     *     <li>csusm-login.com: the school's name inside another domain</li>
     *     <li>csusm.edu.verify-account.xyz: the real domain used as a subdomain</li>
     * </ul>
     * Not lookalikes: csusm.edu itself, its subdomains, other .edu/.gov domains
     * (only real institutions can register those), and vendor subdomains like
     * csusm.instructure.com.
     */
    public static boolean isLookalike(String host, String trusted) {
        if (host == null || trusted == null || host.isEmpty() || trusted.isEmpty()) {
            return false;
        }

        host = host.toLowerCase(Locale.ROOT);
        String trustedBase = baseDomain(trusted);

        if (isSameOrSubdomain(host, trustedBase) || isIpAddress(host)) {
            return false;
        }

        String base = baseDomain(host);

        if (RESTRICTED_TLDS.contains(lastLabel(base))) {
            return false;
        }

        // The full trusted domain appearing inside the subdomain part.
        String sub = host.length() > base.length() ? host.substring(0, host.length() - base.length() - 1) : "";

        if (("." + sub + ".").contains("." + trustedBase + ".")) {
            return true;
        }

        String name = firstLabel(base);
        String trustedName = firstLabel(trustedBase);

        // Short names like "x" or "ups" match too much by accident.
        if (trustedName.length() < 4) {
            return false;
        }

        if (name.contains(trustedName)) {
            return true;
        }

        int distance = Math.min(editDistance(name, trustedName), editDistance(undoHomoglyphs(name), trustedName));
        return distance <= 1;
    }

    /**
     * Number of single-letter edits (insert, delete, replace, or swap two
     * neighbors) to turn one string into the other. "cssum" vs "csusm" is 1.
     */
    public static int editDistance(String a, String b) {
        int[][] d = new int[a.length() + 1][b.length() + 1];

        for (int i = 0; i <= a.length(); i++) {
            d[i][0] = i;
        }

        for (int j = 0; j <= b.length(); j++) {
            d[0][j] = j;
        }

        for (int i = 1; i <= a.length(); i++) {
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                d[i][j] = Math.min(Math.min(d[i - 1][j] + 1, d[i][j - 1] + 1), d[i - 1][j - 1] + cost);

                if (i > 1 && j > 1 && a.charAt(i - 1) == b.charAt(j - 2) && a.charAt(i - 2) == b.charAt(j - 1)) {
                    d[i][j] = Math.min(d[i][j], d[i - 2][j - 2] + 1);
                }
            }
        }

        return d[a.length()][b.length()];
    }

    /** Reverses common visual tricks: "rn" for "m", "vv" for "w", digits for letters. */
    static String undoHomoglyphs(String name) {
        return name.replace("rn", "m")
                .replace("vv", "w")
                .replace('0', 'o')
                .replace('1', 'l')
                .replace('3', 'e')
                .replace('5', 's');
    }

    private static String firstLabel(String domain) {
        int dot = domain.indexOf('.');
        return dot >= 0 ? domain.substring(0, dot) : domain;
    }

    private static String lastLabel(String domain) {
        int dot = domain.lastIndexOf('.');
        return dot >= 0 ? domain.substring(dot + 1) : domain;
    }
}
