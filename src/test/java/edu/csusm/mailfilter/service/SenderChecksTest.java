package edu.csusm.mailfilter.service;

import edu.csusm.mailfilter.store.CompaniesStore;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SenderChecksTest {

    private final CompaniesStore store = storeAllowingCsusm();

    @Test
    void displayNameClaimingCsusmFromGmailIsFlagged() {
        List<String> reasons = check("\"CSUSM IT Service Desk\" <helpdesk.csusm@gmail.com>", List.of(), false);

        assertHas(reasons, "Display name claims to be CSUSM");
    }

    @Test
    void displayNameWithFullSchoolNameIsFlagged() {
        List<String> reasons = check("Cal State San Marcos Payroll <payroll@payroll-update.net>", List.of(), false);

        assertHas(reasons, "Display name claims to be CSUSM");
    }

    @Test
    void displayNameShowingAnotherAddressIsFlagged() {
        List<String> reasons = check("\"it@csusm.edu\" <alerts@mailer.example>", List.of(), false);

        assertHas(reasons, "Display name shows it@csusm.edu but the real sender is @mailer.example");
    }

    @Test
    void realCsusmSenderWithSchoolNameIsFine() {
        List<String> reasons = check("CSUSM Registrar <registrar@csusm.edu>", List.of(), true);

        assertEquals(List.of(), reasons);
    }

    @Test
    void replyToFreemailFromRealCampusAccountIsFlagged() {
        // A hacked campus account: DMARC passes, but replies go to the scammer.
        List<String> reasons = check("Prof. Smith <jsmith@csusm.edu>",
                List.of("Prof Smith <jsmith.office@gmail.com>"), true);

        assertHas(reasons, "Replies go to jsmith.office@gmail.com");
    }

    @Test
    void replyToElsewhereFromUnverifiedTrustedSenderIsFlagged() {
        List<String> reasons = check("IT <it@csusm.edu>", List.of("support@helpdesk-portal.net"), false);

        assertHas(reasons, "Replies go to support@helpdesk-portal.net");
    }

    @Test
    void ordinaryNewsletterReplyToIsFine() {
        // A store sending from one domain with replies to its support domain is normal.
        List<String> reasons = check("Shop <news@shop.example>", List.of("help@shopsupport.example"), true);

        assertEquals(List.of(), reasons);
    }

    @Test
    void replyToSameOrganizationIsFine() {
        List<String> reasons = check("Advising <noreply@csusm.edu>", List.of("advising@mail.csusm.edu"), true);

        assertEquals(List.of(), reasons);
    }

    @Test
    void lookalikeSenderDomainIsFlagged() {
        List<String> reasons = check("Financial Aid <aid@csusm-finaid.com>", List.of(), false);

        assertHas(reasons, "Sender domain imitates csusm.edu: csusm-finaid.com");
    }

    @Test
    void allowedDomainIsNotTreatedAsLookalike() {
        // The athletics site really is csusmcougars.com; allow-listing it clears the warning.
        CompaniesStore withAthletics = storeAllowingCsusm();
        withAthletics.addAllowed("csusmcougars.com");

        List<String> reasons = SenderChecks.check("Cougars <news@csusmcougars.com>", List.of(), true, withAthletics);

        assertEquals(List.of(), reasons);
    }

    @Test
    void displayNameParsing() {
        assertEquals("CSUSM IT", SenderChecks.displayName("\"CSUSM IT\" <a@b.com>"));
        assertEquals("Jane Doe", SenderChecks.displayName("Jane Doe <jane@b.com>"));
        assertEquals("", SenderChecks.displayName("jane@b.com"));
        assertEquals("", SenderChecks.displayName(null));
    }

    private List<String> check(String from, List<String> replyTo, boolean verified) {
        return SenderChecks.check(from, replyTo, verified, store);
    }

    private static CompaniesStore storeAllowingCsusm() {
        CompaniesStore store = new CompaniesStore();
        store.addAllowed("csusm.edu");
        return store;
    }

    private static void assertHas(List<String> reasons, String expectedPrefix) {
        assertTrue(reasons.stream().anyMatch(r -> r.startsWith(expectedPrefix)),
                "expected a reason starting with \"" + expectedPrefix + "\" but got " + reasons);
    }
}
