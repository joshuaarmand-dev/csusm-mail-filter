package edu.csusm.mailfilter.ui;

import edu.csusm.mailfilter.model.Category;
import edu.csusm.mailfilter.model.Msg;

import java.awt.Color;
import java.util.List;

/**
 * Builds the details panel for one message: a verdict in plain language,
 * then everything the scan found out, so the user can see exactly why the
 * message landed where it did.
 */
public final class MessageDetails {

    /** Long marketing emails can contain hundreds of links. */
    static final int MAX_LINKS_SHOWN = 50;

    private MessageDetails() {
    }

    /** Short verdict shown in the colored banner. */
    static String headline(Category category) {
        return switch (category) {
            case SAFE_GENERAL -> "Verified sender";
            case SAFE_CANVAS -> "Canvas notification";
            case SAFE_TEAMS -> "Teams notification";
            case UNFILTERED -> "Not on a trusted list";
            case SPAM -> "Automated bulk mail";
            case UNSAFE -> "Be careful with this one";
        };
    }

    /** One sentence under the verdict explaining what it means for the reader. */
    static String explanation(Category category) {
        return switch (category) {
            case SAFE_GENERAL -> "From CSUSM or a domain you trust, and Gmail confirmed it really came from there.";
            case SAFE_CANVAS -> "Sent by Canvas, and Gmail confirmed it really came from Instructure.";
            case SAFE_TEAMS -> "Sent by Microsoft Teams, and Gmail confirmed it really came from Microsoft.";
            case UNFILTERED -> "No warning signs, but the sender isn't CSUSM or a domain you've allowed.";
            case SPAM -> "Promotions, newsletters and mass announcements. Usually harmless, rarely urgent.";
            case UNSAFE -> "It matched the warning signs below. Don't click links or reply until you've checked the sender.";
        };
    }

    // ---- Plain text (used by tests and for copying) -------------------------

    public static String describe(Msg msg) {
        if (msg == null) {
            return "Select a message to see why it was classified the way it was.";
        }

        StringBuilder out = new StringBuilder();

        out.append("Subject:   ").append(nullToEmpty(msg.subject)).append('\n');
        out.append("From:      ").append(nullToEmpty(msg.from)).append('\n');
        out.append("Received:  ").append(nullToEmpty(msg.received)).append('\n');
        out.append("Tab:       ").append(tabName(msg)).append('\n');
        out.append("Sender:    ").append(msg.auth == null || msg.auth.isBlank() ? "Not checked" : msg.auth)
                .append('\n');

        out.append('\n');

        if (msg.reasons == null || msg.reasons.isEmpty()) {
            out.append("No risk indicators found.\n");
        } else {
            out.append("Why it was flagged:\n");

            for (String reason : msg.reasons) {
                out.append("  • ").append(reason).append('\n');
            }
        }

        out.append('\n');

        int linkCount = (msg.links == null) ? 0 : msg.links.size();

        if (linkCount == 0) {
            out.append("No web links found.\n");
        } else {
            out.append("Links checked (").append(linkCount).append("):\n");

            for (int i = 0; i < Math.min(linkCount, MAX_LINKS_SHOWN); i++) {
                out.append("  ").append(msg.links.get(i)).append('\n');
            }

            if (linkCount > MAX_LINKS_SHOWN) {
                out.append("  … and ").append(linkCount - MAX_LINKS_SHOWN).append(" more\n");
            }
        }

        int attachmentCount = (msg.attachments == null) ? 0 : msg.attachments.size();

        if (attachmentCount > 0) {
            out.append('\n').append("Attachments (").append(attachmentCount).append("):\n");

            for (String name : msg.attachments) {
                out.append("  ").append(name).append('\n');
            }
        }

        return out.toString();
    }

    static String tabName(Msg msg) {
        return switch (msg.category) {
            case SAFE_GENERAL -> "Safe / General (verified sender)";
            case SAFE_CANVAS -> "Safe / Canvas (verified Canvas notification)";
            case SAFE_TEAMS -> "Safe / Teams (verified Teams notification)";
            case UNFILTERED -> "Unfiltered (no risk indicators)";
            case SPAM -> "Unsafe / Spam & promotions (automated bulk mail)";
            case UNSAFE -> "Unsafe";
        };
    }

    // ---- HTML for the details panel ----------------------------------------

    /**
     * The details panel as simple HTML for a JEditorPane. Every value taken
     * from the email is escaped: subjects and sender names are written by
     * strangers and must never be read as markup.
     */
    public static String describeHtml(Msg msg, Theme theme) {
        String text = Theme.hex(theme.text);
        String muted = Theme.hex(theme.mutedText);
        String line = Theme.hex(theme.line);

        StringBuilder html = new StringBuilder("<html><body style='margin:0; padding:18px 20px; color:")
                .append(text).append("; background:").append(Theme.hex(theme.surface)).append(";'>");

        if (msg == null) {
            html.append("<p style='color:").append(muted).append("; font-size:13px; margin-top:40px;'>")
                    .append("Select a message to see why it landed in this tab.</p></body></html>");
            return html.toString();
        }

        Color color = theme.colorOf(msg.category);
        String accent = Theme.hex(color);

        // Verdict banner
        html.append("<table width='100%' cellspacing='0' cellpadding='0' style='background:")
                .append(Theme.hex(theme.tint(color))).append(";'><tr>")
                .append("<td width='5' style='background:").append(accent).append(";'></td>")
                .append("<td style='padding:12px 14px;'>")
                .append("<div style='font-size:15px; font-weight:bold; color:").append(accent).append(";'>")
                .append(escape(headline(msg.category))).append("</div>")
                .append("<div style='font-size:12px; color:").append(muted).append("; margin-top:3px;'>")
                .append(escape(msg.category.fullName())).append("</div>")
                .append("<div style='font-size:12px; margin-top:6px;'>")
                .append(escape(explanation(msg.category))).append("</div>")
                .append("</td></tr></table>");

        // Subject and sender
        html.append("<div style='font-size:16px; font-weight:bold; margin-top:16px;'>")
                .append(escape(msg.subject)).append("</div>");

        html.append("<table cellspacing='0' cellpadding='0' style='margin-top:10px; font-size:12px;'>");
        row(html, "From", senderText(msg), muted);
        row(html, "Received", msg.received, muted);
        row(html, "Sender check", msg.auth == null || msg.auth.isBlank() ? "Not checked" : msg.auth, muted);
        html.append("</table>");

        // Reasons
        boolean hasReasons = msg.reasons != null && !msg.reasons.isEmpty();
        section(html, hasReasons ? "Why it's here" : "Warning signs", line, muted);

        if (hasReasons) {
            html.append("<table cellspacing='0' cellpadding='0' style='font-size:12px;'>");

            for (String reason : msg.reasons) {
                html.append("<tr><td valign='top' style='color:").append(accent)
                        .append("; padding:2px 8px 2px 0;'>&#9679;</td><td style='padding:2px 0;'>")
                        .append(escape(reason)).append("</td></tr>");
            }

            html.append("</table>");
        } else {
            html.append("<div style='font-size:12px; color:").append(muted).append(";'>None found.</div>");
        }

        // Links
        List<String> links = msg.links == null ? List.of() : msg.links;
        section(html, links.isEmpty() ? "Links" : "Links checked (" + links.size() + ")", line, muted);

        if (links.isEmpty()) {
            html.append("<div style='font-size:12px; color:").append(muted).append(";'>No web links.</div>");
        } else {
            html.append("<div style='font-size:11px; color:").append(muted).append(";'>");

            for (int i = 0; i < Math.min(links.size(), MAX_LINKS_SHOWN); i++) {
                html.append(escape(links.get(i))).append("<br>");
            }

            if (links.size() > MAX_LINKS_SHOWN) {
                html.append("… and ").append(links.size() - MAX_LINKS_SHOWN).append(" more");
            }

            html.append("</div>");
        }

        // Attachments
        List<String> attachments = msg.attachments == null ? List.of() : msg.attachments;

        if (!attachments.isEmpty()) {
            section(html, "Attachments (" + attachments.size() + ")", line, muted);
            html.append("<div style='font-size:12px;'>");

            for (String name : attachments) {
                html.append(escape(name)).append("<br>");
            }

            html.append("</div>");
        }

        html.append("</body></html>");
        return html.toString();
    }

    private static String senderText(Msg msg) {
        if (msg.fromName == null || msg.fromName.isBlank()) {
            return msg.from;
        }

        return msg.fromName + " <" + msg.from + ">";
    }

    private static void row(StringBuilder html, String label, String value, String muted) {
        html.append("<tr><td style='color:").append(muted).append("; padding:2px 14px 2px 0;'>")
                .append(escape(label)).append("</td><td style='padding:2px 0;'>")
                .append(escape(value)).append("</td></tr>");
    }

    private static void section(StringBuilder html, String title, String line, String muted) {
        html.append("<div style='margin-top:16px; padding-top:10px; border-top:1px solid ").append(line)
                .append("; font-size:12px; font-weight:bold; color:").append(muted).append("; margin-bottom:6px;'>")
                .append(escape(title)).append("</div>");
    }

    /** Escapes text for HTML so email content is shown, never interpreted. */
    static String escape(String value) {
        if (value == null) {
            return "";
        }

        StringBuilder out = new StringBuilder(value.length());

        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);

            switch (c) {
                case '&' -> out.append("&amp;");
                case '<' -> out.append("&lt;");
                case '>' -> out.append("&gt;");
                case '"' -> out.append("&quot;");
                case '\'' -> out.append("&#39;");
                default -> out.append(c);
            }
        }

        return out.toString();
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
