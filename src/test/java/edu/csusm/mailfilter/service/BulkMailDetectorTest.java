package edu.csusm.mailfilter.service;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BulkMailDetectorTest {

    @Test
    void unsubscribeHeaderMeansBulk() {
        List<String> reasons = detect(Map.of("list-unsubscribe", List.of("<https://x.example/u>")),
                List.of(), "updates@store.example", "");

        assertTrue(reasons.contains("Has a mailing-list unsubscribe header"), reasons.toString());
    }

    @Test
    void gmailPromotionsLabelMeansBulk() {
        List<String> reasons = detect(Map.of(), List.of("INBOX", "CATEGORY_PROMOTIONS"), "jane@store.example", "");

        assertTrue(reasons.contains("Gmail filed it under Promotions"));
    }

    @Test
    void marketingServiceHeaderMeansBulk() {
        List<String> reasons = detect(Map.of("x-sg-eid", List.of("abc")), List.of(), "jane@store.example", "");

        assertTrue(reasons.contains("Sent through an email marketing service"));
    }

    @Test
    void precedenceBulkMeansBulk() {
        List<String> reasons = detect(Map.of("precedence", List.of("bulk")), List.of(), "jane@org.example", "");

        assertTrue(reasons.get(0).startsWith("Marked as bulk mail"));
    }

    @Test
    void schoolNoReplyAnnouncementIsBulk() {
        List<String> reasons = detect(Map.of(), List.of(), "no-reply@csusm.edu", "Campus will be closed Monday.");

        assertEquals(List.of("Sent from an automated address (no-reply@)"), reasons);
    }

    @Test
    void personalEmailIsNotBulk() {
        assertTrue(detect(Map.of(), List.of("INBOX"), "jsmith@csusm.edu", "See you in office hours.").isEmpty());
    }

    @Test
    void oneWeakSignIsNotEnough() {
        // A person who happens to write "unsubscribe" isn't a newsletter.
        assertTrue(detect(Map.of(), List.of(), "jane@example.com", "How do I unsubscribe from that list?").isEmpty());
    }

    @Test
    void twoWeakSignsAreEnough() {
        assertFalse(detect(Map.of(), List.of(), "info@club.example", "Meeting Friday. Unsubscribe here.").isEmpty());
    }

    private static List<String> detect(Map<String, List<String>> headers, List<String> labels,
                                       String email, String body) {
        return BulkMailDetector.detect(headers, labels, email, body);
    }
}
