package edu.csusm.mailfilter.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ScamChecksTest {

    @Test
    void allCapsOfferFromGmailWithNoBodyIsAScam() {
        // The exact pattern: shouting subject, personal account, nothing in the body.
        ScamChecks.Result result = ScamChecks.check(
                "PAID RESEARCH ASSISTANT POSITION AVAILABLE", "", "gmail.com", false);

        assertTrue(result.scam());
        assertHas(result, "Subject is written in ALL CAPS");
        assertHas(result, "Sent from a personal email account (@gmail.com)");
        assertHas(result, "Email has no body text");
    }

    @Test
    void fakeJobOfferFromGmailIsAScamEvenInNormalCase() {
        ScamChecks.Result result = ScamChecks.check("Part-time job opportunity",
                "Hello student, I need a personal assistant. Flexible hours, $500 weekly. Text me at 555-0100.",
                "gmail.com", false);

        assertTrue(result.scam());
        assertHas(result, "Too-good-to-be-true wording");
        assertHas(result, "Promises money ($500");
    }

    @Test
    void prizeScamIsCaught() {
        ScamChecks.Result result = ScamChecks.check("CONGRATULATIONS!!! YOU'VE WON",
                "You've won a $1,000 gift card. Claim your prize now.", "outlook.com", false);

        assertTrue(result.scam());
    }

    @Test
    void scamFromCompromisedSchoolAccountIsCaughtWithoutFreemail() {
        ScamChecks.Result result = ScamChecks.check("URGENT: PART TIME JOB $400/WEEK", "Reply asap.",
                "csusm.edu", false);

        assertTrue(result.scam());
    }

    @Test
    void friendsEmptyEmailIsNotAScam() {
        // Freemail + empty body, but nothing about the content is suspicious.
        assertFalse(ScamChecks.check("lunch?", "", "gmail.com", false).scam());
    }

    @Test
    void friendsShortCapsEmailIsNotAScam() {
        assertFalse(ScamChecks.check("HAPPY BIRTHDAY BRO", "have a great day", "gmail.com", false).scam());
    }

    @Test
    void ordinaryCourseEmailIsNotAScam() {
        assertFalse(ScamChecks.check("CS 311 lecture notes",
                "Today we covered inheritance and cryptography basics. Homework due Friday.",
                "csusm.edu", false).scam());
    }

    @Test
    void wholeWordsOnlySoCryptographyIsNotCrypto() {
        assertFalse(ScamChecks.check("Cryptography seminar", "Join us for a cryptography talk.",
                "gmail.com", false).scam());
    }

    @Test
    void bulkPromotionNeedsMuchStrongerEvidence() {
        // A store giveaway: bait + money + shouting, but it's a real promotion.
        ScamChecks.Result promo = ScamChecks.check("WIN A $500 GIFT CARD",
                "Enter our holiday giveaway. Unsubscribe anytime.", "store.example", true);

        assertFalse(promo.scam(), "bulk mail should stay in Spam unless the evidence is overwhelming");
    }

    @Test
    void reasonsAreOnlyReportedWhenFlagged() {
        assertTrue(ScamChecks.check("lunch?", "", "gmail.com", false).reasons().isEmpty());
    }

    @Test
    void shoutingIgnoresShortSubjects() {
        assertFalse(ScamChecks.isShouting("FYI"));
        assertFalse(ScamChecks.isShouting("Meeting Notes For Monday"));
        assertTrue(ScamChecks.isShouting("FREE MONEY FOR STUDENTS"));
    }

    private static void assertHas(ScamChecks.Result result, String prefix) {
        assertTrue(result.reasons().stream().anyMatch(r -> r.startsWith(prefix)),
                "expected a reason starting with \"" + prefix + "\" but got " + result.reasons());
    }
}
