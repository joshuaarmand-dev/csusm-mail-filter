package edu.csusm.mailfilter.service;

import edu.csusm.mailfilter.util.Domains;

import java.util.List;
import java.util.Locale;

/**
 * Recognizes notification emails from the school's own tools, which get their
 * own tabs under Safe. A message only counts once Gmail has verified the sender
 * (see {@link SenderAuth}); a look-alike "Canvas" email from anywhere else does not.
 */
public final class NotificationSources {

    /** Canvas sends from notifications@instructure.com. */
    static final List<String> CANVAS_DOMAINS = List.of("instructure.com");

    /** Teams sends chat, mention and channel notifications from these. */
    static final List<String> TEAMS_DOMAINS = List.of("teams.mail.microsoft", "email.teams.microsoft.com");

    private NotificationSources() {
    }

    public static boolean isCanvas(String senderDomain) {
        return matchesAny(senderDomain, CANVAS_DOMAINS);
    }

    /**
     * Teams notifications come from Teams' own sending domains. Microsoft also
     * sends some from microsoft.com, so those count only when the display name
     * says Teams, which keeps account-security and billing mail out of this tab.
     */
    public static boolean isTeams(String senderDomain, String displayName) {
        if (matchesAny(senderDomain, TEAMS_DOMAINS)) {
            return true;
        }

        String name = displayName == null ? "" : displayName.toLowerCase(Locale.ROOT);
        return Domains.isSameOrSubdomain(senderDomain, "microsoft.com") && name.contains("teams");
    }

    private static boolean matchesAny(String domain, List<String> candidates) {
        for (String candidate : candidates) {
            if (Domains.isSameOrSubdomain(domain, candidate)) {
                return true;
            }
        }

        return false;
    }
}
