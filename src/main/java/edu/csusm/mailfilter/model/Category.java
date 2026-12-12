package edu.csusm.mailfilter.model;

/**
 * The single place a scanned message is filed. Categories are grouped into the
 * app's three main tabs: Safe, Unfiltered and Unsafe.
 *
 * <p>Categories are mutually exclusive. When a message matches more than one,
 * danger wins: a risky message from a trusted sender is still {@link #UNSAFE}.</p>
 */
public enum Category {
    /** Verified mail from CSUSM or an allowed domain that isn't Canvas, Teams or bulk mail. */
    SAFE_GENERAL(Group.SAFE, "General"),

    /** Verified Canvas (Instructure) notifications. */
    SAFE_CANVAS(Group.SAFE, "Canvas"),

    /** Verified Microsoft Teams notifications: chats, mentions and team posts. */
    SAFE_TEAMS(Group.SAFE, "Teams"),

    /** Personal or one-off mail with no risk indicators from a sender that isn't on a trusted list. */
    UNFILTERED(Group.UNFILTERED, "Unfiltered"),

    /** Automated bulk mail: promotions, newsletters and mass announcements, including from the school. */
    SPAM(Group.UNSAFE, "Spam & promotions"),

    /** Matched at least one danger rule: phishing, spoofing, scams, risky links or attachments. */
    UNSAFE(Group.UNSAFE, "Unsafe");

    /** The app's three main tabs. */
    public enum Group {
        SAFE("Safe"),
        UNFILTERED("Unfiltered"),
        UNSAFE("Unsafe");

        public final String label;

        Group(String label) {
            this.label = label;
        }
    }

    public final Group group;

    /** Name shown on the sub-tab, e.g. "Canvas". */
    public final String label;

    Category(Group group, String label) {
        this.group = group;
        this.label = label;
    }

    /** "Safe / Canvas" style name, used in exports and the details panel. */
    public String fullName() {
        return group == Group.UNFILTERED ? group.label : group.label + " / " + label;
    }
}
