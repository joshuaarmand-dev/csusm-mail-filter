package edu.csusm.mailfilter.model;

import java.util.List;

public class LinkScanResult {
    /** Reason prefixes that are common in ordinary marketing mail, so they are weak evidence alone. */
    public static final List<String> WEAK_PREFIXES = List.of("Redirector: ", "Risky TLD: ");

    public final boolean suspicious;
    public final List<String> reasons;

    /** Every web link that was checked, after unwrapping SafeLinks-style wrappers. */
    public final List<String> links;

    public LinkScanResult(boolean suspicious, List<String> reasons) {
        this(suspicious, reasons, List.of());
    }

    public LinkScanResult(boolean suspicious, List<String> reasons, List<String> links) {
        this.suspicious = suspicious;
        this.reasons = reasons;
        this.links = links;
    }

    /**
     * True when at least one reason is a strong sign of phishing (a lookalike
     * domain, a mismatched link, an IP address...), not just a URL shortener
     * or an unusual domain ending, which newsletters use all the time.
     */
    public boolean hasStrongReason() {
        for (String reason : reasons) {
            if (WEAK_PREFIXES.stream().noneMatch(reason::startsWith)) {
                return true;
            }
        }

        return false;
    }
}
