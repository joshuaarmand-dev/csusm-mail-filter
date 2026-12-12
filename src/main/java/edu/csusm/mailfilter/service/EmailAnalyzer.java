package edu.csusm.mailfilter.service;

import edu.csusm.mailfilter.model.Analysis;
import edu.csusm.mailfilter.model.Category;
import edu.csusm.mailfilter.model.LinkScanResult;
import edu.csusm.mailfilter.model.Msg;
import edu.csusm.mailfilter.store.CompaniesStore;
import edu.csusm.mailfilter.util.EmailUtils;

import com.google.api.services.gmail.model.Message;
import com.google.api.services.gmail.model.MessagePart;
import com.google.api.services.gmail.model.MessagePartHeader;

import org.jsoup.Jsoup;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class EmailAnalyzer {
    private static final DateTimeFormatter WHEN =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault());

    private static final Pattern CHARSET =
            Pattern.compile("(?i)charset\\s*=\\s*\"?([^\";\\s]+)");

    /** How much of the body to show as a preview under the subject. */
    static final int SNIPPET_LENGTH = 140;

    private final LinkScanner linkScanner;

    public EmailAnalyzer(LinkScanner linkScanner) {
        this.linkScanner = linkScanner;
    }

    public Analysis analyzeMessages(List<Message> messages, CompaniesStore store) {
        Analysis out = new Analysis();

        for (Message message : messages) {
            out.add(analyze(message, store));
        }

        return out;
    }

    /** Reads one message, runs every check, and files it in exactly one category. */
    Msg analyze(Message message, CompaniesStore store) {
        String id = message.getId();
        Map<String, List<String>> headers = headers(message);

        String subject = first(headers, "subject", "(no subject)");
        String fromHeader = first(headers, "from", "");
        long receivedMillis = message.getInternalDate() == null ? 0 : message.getInternalDate();
        String receivedAt = receivedMillis == 0 ? "" : WHEN.format(Instant.ofEpochMilli(receivedMillis));

        String email = EmailUtils.extractEmail(fromHeader);
        Bodies bodies = extractBodies(message);
        String visibleText = visibleText(bodies);
        String webLink = "https://mail.google.com/mail/u/0/#inbox/" + id;

        Msg row = new Msg(id, subject, email, receivedAt, webLink);
        row.fromName = SenderChecks.displayName(fromHeader);
        row.snippet = snippet(visibleText);
        row.receivedMillis = receivedMillis;

        boolean fromSchool = EmailUtils.isCsusm(email);
        String senderDomain = EmailUtils.senderDomain(email);
        boolean fromAllowed = store.isAllowed(senderDomain);
        boolean fromBlocked = store.isBlocked(senderDomain);
        boolean claimsTrustedSender = fromSchool || fromAllowed;

        SenderAuth auth = SenderAuth.evaluate(headers.getOrDefault("authentication-results", List.of()), senderDomain);
        boolean verified = auth.status == SenderAuth.Status.PASS;
        row.auth = auth.summary;

        // ---- Danger: any of these files the message under Unsafe ----------
        List<String> danger = new ArrayList<>();

        if (claimsTrustedSender && auth.status == SenderAuth.Status.FAIL) {
            // Claims to be CSUSM or an allowed partner, but Gmail says the
            // From domain was forged. A classic spoofing attempt.
            danger.add("Claims to be from " + senderDomain + " but failed authentication (" + auth.summary + ")");
        }

        if (fromBlocked) {
            danger.add("Sender in block list: " + senderDomain);
        }

        danger.addAll(SenderChecks.check(fromHeader, headers.getOrDefault("reply-to", List.of()), verified, store));

        row.attachments = attachmentNames(message);
        danger.addAll(AttachmentChecks.check(row.attachments));

        LinkScanResult links = linkScanner.scan(bodies.html(), bodies.text(), store);
        row.links = links.links;

        List<String> bulk = BulkMailDetector.detect(headers, message.getLabelIds(), email, visibleText);
        ScamChecks.Result scam = ScamChecks.check(subject, visibleText, senderDomain, !bulk.isEmpty());

        if (scam.scam()) {
            danger.addAll(scam.reasons());
        }

        boolean strongLinkSign = links.hasStrongReason();

        // ---- File it -------------------------------------------------------
        List<String> reasons = new ArrayList<>(danger);
        reasons.addAll(links.reasons);

        Category category;

        if (!danger.isEmpty() || strongLinkSign) {
            category = Category.UNSAFE;
        } else if (verified && NotificationSources.isCanvas(senderDomain)) {
            category = Category.SAFE_CANVAS;
        } else if (verified && NotificationSources.isTeams(senderDomain, row.fromName)) {
            category = Category.SAFE_TEAMS;
        } else if (!bulk.isEmpty()) {
            // Weak link signs (shorteners, tracking redirects) are normal in
            // newsletters, so bulk mail with only those is Spam, not Unsafe.
            category = Category.SPAM;
            reasons.addAll(0, bulk);
        } else if (links.suspicious) {
            category = Category.UNSAFE;
        } else if (claimsTrustedSender && verified) {
            // A trusted domain only counts once Gmail has verified the sender.
            category = Category.SAFE_GENERAL;
        } else {
            category = Category.UNFILTERED;
        }

        row.category = category;
        row.reasons = reasons;
        return row;
    }

    /** Every top-level header, by lowercase name, in the order they appear. */
    static Map<String, List<String>> headers(Message message) {
        Map<String, List<String>> headers = new LinkedHashMap<>();

        if (message.getPayload() == null || message.getPayload().getHeaders() == null) {
            return headers;
        }

        for (MessagePartHeader header : message.getPayload().getHeaders()) {
            if (header.getName() == null || header.getValue() == null) {
                continue;
            }

            headers.computeIfAbsent(header.getName().toLowerCase(Locale.ROOT), k -> new ArrayList<>())
                    .add(header.getValue());
        }

        return headers;
    }

    private static String first(Map<String, List<String>> headers, String name, String fallback) {
        List<String> values = headers.get(name);
        return (values == null || values.isEmpty()) ? fallback : values.get(0);
    }

    /** What a reader actually sees: the HTML body's text, or the plain-text body. */
    static String visibleText(Bodies bodies) {
        String text = bodies.html().isBlank() ? bodies.text() : Jsoup.parse(bodies.html()).text();
        return text.replaceAll("\\s+", " ").strip();
    }

    static String snippet(String visibleText) {
        if (visibleText.length() <= SNIPPET_LENGTH) {
            return visibleText;
        }

        return visibleText.substring(0, SNIPPET_LENGTH).strip() + "\u2026";
    }

    /** File names of every attachment in the message, including nested parts. */
    static List<String> attachmentNames(Message message) {
        List<String> names = new ArrayList<>();

        if (message.getPayload() != null) {
            collectAttachmentNames(message.getPayload(), names);
        }

        return names;
    }

    private static void collectAttachmentNames(MessagePart part, List<String> names) {
        if (part.getFilename() != null && !part.getFilename().isBlank()) {
            names.add(part.getFilename());
        }

        if (part.getParts() != null) {
            for (MessagePart child : part.getParts()) {
                collectAttachmentNames(child, names);
            }
        }
    }

    /** The readable bodies of a message. Either may be empty, never null. */
    record Bodies(String html, String text) {
    }

    /**
     * Collects every text/html and text/plain part of a message.
     *
     * <p>Most mail is multipart/alternative with the plain-text part first.
     * Returning only the first part with data (the old behavior) meant the
     * HTML, where the real links are, was never scanned.</p>
     */
    static Bodies extractBodies(Message message) {
        StringBuilder html = new StringBuilder();
        StringBuilder text = new StringBuilder();

        if (message.getPayload() != null) {
            collectBodies(message.getPayload(), html, text);
        }

        return new Bodies(html.toString(), text.toString());
    }

    private static void collectBodies(MessagePart part, StringBuilder html, StringBuilder text) {
        String mimeType = (part.getMimeType() == null)
                ? ""
                : part.getMimeType().toLowerCase(Locale.ROOT);

        if (part.getBody() != null && part.getBody().getData() != null) {
            String decoded = decode(part.getBody().getData(), charsetOf(part));

            if (mimeType.startsWith("text/html")) {
                html.append(decoded).append('\n');
            } else if (mimeType.startsWith("text/plain") || mimeType.isEmpty()) {
                text.append(decoded).append('\n');
            }
        }

        if (part.getParts() != null) {
            for (MessagePart childPart : part.getParts()) {
                collectBodies(childPart, html, text);
            }
        }
    }

    private static String decode(String base64Url, Charset charset) {
        try {
            return new String(Base64.getUrlDecoder().decode(base64Url), charset);
        } catch (IllegalArgumentException e) {
            return "";
        }
    }

    /** Charset from the part's Content-Type header, defaulting to UTF-8. */
    private static Charset charsetOf(MessagePart part) {
        if (part.getHeaders() != null) {
            for (MessagePartHeader header : part.getHeaders()) {
                if (!"content-type".equalsIgnoreCase(header.getName()) || header.getValue() == null) {
                    continue;
                }

                Matcher matcher = CHARSET.matcher(header.getValue());

                if (matcher.find()) {
                    try {
                        return Charset.forName(matcher.group(1));
                    } catch (IllegalArgumentException e) {
                        // Unknown or misspelled charset; fall back to UTF-8.
                    }
                }
            }
        }

        return StandardCharsets.UTF_8;
    }
}
