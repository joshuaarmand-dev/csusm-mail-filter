package edu.csusm.mailfilter.service;

import edu.csusm.mailfilter.store.CompaniesStore;
import edu.csusm.mailfilter.util.Domains;
import edu.csusm.mailfilter.util.EmailUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Checks on who a message claims to be from, beyond the address itself.
 * Each method returns human-readable reasons; an empty list means nothing was found.
 */
public final class SenderChecks {

    /** Ways people write the school's name in a display name. */
    private static final List<String> SCHOOL_NAMES = List.of(
            "csusm", "cal state san marcos", "cal state university san marcos",
            "california state university san marcos", "csu san marcos"
    );

    private static final Pattern EMAIL_ADDRESS =
            Pattern.compile("[A-Za-z0-9._%+-]+@([A-Za-z0-9-]+(?:\\.[A-Za-z0-9-]+)+)");

    private SenderChecks() {
    }

    /**
     * Runs every sender check.
     *
     * @param fromHeader      the raw From header, e.g. {@code "CSUSM IT" <helpdesk@gmail.com>}
     * @param replyToHeaders  values of any Reply-To headers
     * @param verified        whether Gmail verified the sender's domain (DMARC/DKIM pass)
     */
    public static List<String> check(String fromHeader, List<String> replyToHeaders,
                                     boolean verified, CompaniesStore store) {
        String email = EmailUtils.extractEmail(fromHeader);
        String senderDomain = EmailUtils.senderDomain(email);
        boolean trustedSender = EmailUtils.isCsusm(email) || (store != null && store.isAllowed(senderDomain));

        List<String> reasons = new ArrayList<>();
        reasons.addAll(checkDisplayName(fromHeader, senderDomain, trustedSender));
        reasons.addAll(checkReplyTo(replyToHeaders, senderDomain, trustedSender, verified));

        if (!trustedSender) {
            reasons.addAll(checkLookalikeSender(senderDomain, store));
        }

        return reasons;
    }

    /**
     * The display name is the part people actually read. Scammers put a trusted
     * name or address there while sending from somewhere else:
     * {@code "CSUSM IT Service Desk" <x@gmail.com>} or
     * {@code "it@csusm.edu" <x@evil.example>}.
     */
    static List<String> checkDisplayName(String fromHeader, String senderDomain, boolean trustedSender) {
        List<String> reasons = new ArrayList<>();
        String name = displayName(fromHeader);

        if (name.isEmpty() || senderDomain.isEmpty()) {
            return reasons;
        }

        Matcher address = EMAIL_ADDRESS.matcher(name);

        if (address.find()) {
            String shownDomain = address.group(1).toLowerCase(Locale.ROOT);

            if (!Domains.sameBase(shownDomain, senderDomain)) {
                reasons.add("Display name shows " + address.group() + " but the real sender is @" + senderDomain);
                return reasons;
            }
        }

        if (!trustedSender) {
            String lower = name.toLowerCase(Locale.ROOT);

            for (String school : SCHOOL_NAMES) {
                if (lower.contains(school)) {
                    reasons.add("Display name claims to be CSUSM (\"" + name + "\") but sender is @" + senderDomain);
                    break;
                }
            }
        }

        return reasons;
    }

    /**
     * Reply-To decides where your answer goes. A common university scam is a
     * message from a real (possibly hacked) campus account with replies set to
     * a Gmail address the scammer controls.
     */
    static List<String> checkReplyTo(List<String> replyToHeaders, String senderDomain,
                                     boolean trustedSender, boolean verified) {
        List<String> reasons = new ArrayList<>();

        if (replyToHeaders == null || senderDomain.isEmpty()) {
            return reasons;
        }

        for (String header : replyToHeaders) {
            if (header == null) {
                continue;
            }

            Matcher matcher = EMAIL_ADDRESS.matcher(header);

            while (matcher.find()) {
                String replyDomain = matcher.group(1).toLowerCase(Locale.ROOT);

                if (Domains.sameBase(replyDomain, senderDomain)) {
                    continue;
                }

                boolean freemailRedirect = Domains.isFreemail(replyDomain) && !Domains.isFreemail(senderDomain);
                boolean unverifiedTrusted = trustedSender && !verified;

                if (freemailRedirect || unverifiedTrusted) {
                    reasons.add("Replies go to " + matcher.group() + ", not @" + senderDomain);
                    return reasons;
                }
            }
        }

        return reasons;
    }

    /** A sender domain made to resemble csusm.edu or an allowed domain. */
    static List<String> checkLookalikeSender(String senderDomain, CompaniesStore store) {
        List<String> reasons = new ArrayList<>();
        TreeSet<String> trusted = new TreeSet<>();
        trusted.add(Domains.SCHOOL_DOMAIN);

        if (store != null) {
            trusted.addAll(store.allowedDomains());
        }

        for (String domain : trusted) {
            if (Domains.isLookalike(senderDomain, domain)) {
                reasons.add("Sender domain imitates " + domain + ": " + senderDomain);
                break;
            }
        }

        return reasons;
    }

    /** The name before the address in a From header, without quotes. */
    static String displayName(String fromHeader) {
        if (fromHeader == null) {
            return "";
        }

        int lt = fromHeader.indexOf('<');

        if (lt <= 0) {
            return "";
        }

        return fromHeader.substring(0, lt).trim().replaceAll("^\"|\"$", "").trim();
    }
}
