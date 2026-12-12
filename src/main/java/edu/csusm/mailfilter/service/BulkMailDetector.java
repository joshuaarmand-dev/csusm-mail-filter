package edu.csusm.mailfilter.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Spots automated bulk mail: promotions, newsletters and mass announcements
 * from companies, organizations or the school itself. These go to
 * Unsafe / Spam &amp; promotions.
 *
 * <p>Mailing software leaves fingerprints a person writing an email doesn't:
 * unsubscribe headers, mailing-list ids, marketing-service headers, or a
 * "no-reply" sender. Gmail's own Promotions label counts too.</p>
 */
public final class BulkMailDetector {

    /** Headers added by email marketing services (Mailchimp, SendGrid, Mailgun, Salesforce...). */
    private static final List<String> MARKETING_HEADER_PREFIXES = List.of(
            "x-mailchimp", "x-mc-user", "x-sg-eid", "x-sg-id", "x-mailgun", "x-campaign", "x-campaignid",
            "x-sfmc", "x-marketo", "x-hubspot", "x-constantcontact", "x-roving", "x-emarsys",
            "x-klaviyo", "x-sendinblue", "x-brevo", "x-mailjet", "x-postmark-tag", "x-pm-message-id"
    );

    /** Sender names used only by automated systems. */
    private static final Pattern AUTOMATED_SENDER = Pattern.compile(
            "^(no-?reply|do-?not-?reply|donotreply|newsletter|newsletters|news|marketing|promo|promotions|"
                    + "offers|deals|announce|announcements|mailer|mailer-daemon|notifications?|alerts?|updates)"
                    + "([-._+].*)?@");

    private static final Pattern WEAK_SENDER = Pattern.compile("^(info|hello|team|events|contact)@");

    private BulkMailDetector() {
    }

    /** The reasons a message looks automated, or an empty list if it doesn't. */
    public static List<String> detect(Map<String, List<String>> headers, List<String> labelIds,
                                      String senderEmail, String bodyText) {
        List<String> strong = new ArrayList<>();
        List<String> weak = new ArrayList<>();

        if (labelIds != null && labelIds.contains("CATEGORY_PROMOTIONS")) {
            strong.add("Gmail filed it under Promotions");
        }

        if (has(headers, "list-unsubscribe")) {
            strong.add("Has a mailing-list unsubscribe header");
        } else if (has(headers, "list-id")) {
            strong.add("Sent to a mailing list");
        }

        String precedence = first(headers, "precedence").toLowerCase(Locale.ROOT);

        if (precedence.contains("bulk") || precedence.contains("list") || precedence.contains("junk")) {
            strong.add("Marked as bulk mail (Precedence: " + precedence.trim() + ")");
        }

        if (headers != null) {
            for (String name : headers.keySet()) {
                if (startsWithAny(name, MARKETING_HEADER_PREFIXES)) {
                    strong.add("Sent through an email marketing service");
                    break;
                }
            }
        }

        String email = senderEmail == null ? "" : senderEmail.toLowerCase(Locale.ROOT);

        if (AUTOMATED_SENDER.matcher(email).find()) {
            strong.add("Sent from an automated address (" + email.substring(0, email.indexOf('@')) + "@)");
        } else if (WEAK_SENDER.matcher(email).find()) {
            weak.add("Sent from a general mailbox (" + email.substring(0, email.indexOf('@')) + "@)");
        }

        if (bodyText != null && bodyText.toLowerCase(Locale.ROOT).contains("unsubscribe")) {
            weak.add("Body has an unsubscribe link");
        }

        // One strong sign is enough. Weak signs only count together, so a
        // personal email that happens to say "unsubscribe" isn't filed as spam.
        if (!strong.isEmpty() || weak.size() >= 2) {
            List<String> all = new ArrayList<>(strong);
            all.addAll(weak);
            return all;
        }

        return List.of();
    }

    private static boolean has(Map<String, List<String>> headers, String name) {
        return headers != null && headers.containsKey(name) && !headers.get(name).isEmpty();
    }

    private static String first(Map<String, List<String>> headers, String name) {
        if (!has(headers, name)) {
            return "";
        }

        String value = headers.get(name).get(0);
        return value == null ? "" : value;
    }

    private static boolean startsWithAny(String value, List<String> prefixes) {
        for (String prefix : prefixes) {
            if (value.startsWith(prefix)) {
                return true;
            }
        }

        return false;
    }
}
