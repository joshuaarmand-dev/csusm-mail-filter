package edu.csusm.mailfilter.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DomainsTest {

    @Test
    void baseDomainStripsSubdomains() {
        assertEquals("csusm.edu", Domains.baseDomain("mail.csusm.edu"));
        assertEquals("csusm.edu", Domains.baseDomain("csusm.edu"));
        assertEquals("example.co.uk", Domains.baseDomain("shop.example.co.uk"));
        assertEquals("10.0.0.1", Domains.baseDomain("10.0.0.1"));
    }

    @Test
    void recognizesIpAddresses() {
        assertTrue(Domains.isIpAddress("192.168.4.20"));
        assertTrue(Domains.isIpAddress("[2001:db8::1]"));
        assertFalse(Domains.isIpAddress("csusm.edu"));
    }

    @Test
    void recognizesFreemail() {
        assertTrue(Domains.isFreemail("gmail.com"));
        assertTrue(Domains.isFreemail("mail.yahoo.com"));
        assertFalse(Domains.isFreemail("csusm.edu"));
    }

    @Test
    void editDistanceCountsSwapsAsOne() {
        assertEquals(0, Domains.editDistance("csusm", "csusm"));
        assertEquals(1, Domains.editDistance("cssum", "csusm"));
        assertEquals(1, Domains.editDistance("csusn", "csusm"));
        assertEquals(2, Domains.editDistance("csun", "csusm"));
    }

    @Test
    void lookalikesOfTheSchoolDomainAreCaught() {
        assertTrue(Domains.isLookalike("cssum.com", "csusm.edu"), "letters swapped");
        assertTrue(Domains.isLookalike("csusm.co", "csusm.edu"), "different ending");
        assertTrue(Domains.isLookalike("csusrn.net", "csusm.edu"), "rn drawn as m");
        assertTrue(Domains.isLookalike("csusm-login.com", "csusm.edu"), "name inside another domain");
        assertTrue(Domains.isLookalike("portal.csusmedu.com", "csusm.edu"), "name inside another domain");
        assertTrue(Domains.isLookalike("csusm.edu.verify-account.xyz", "csusm.edu"), "real domain as subdomain");
    }

    @Test
    void realSchoolAndVendorDomainsAreNotLookalikes() {
        assertFalse(Domains.isLookalike("csusm.edu", "csusm.edu"));
        assertFalse(Domains.isLookalike("mail.csusm.edu", "csusm.edu"));
        // Other Cal State campuses. Only real institutions can register .edu names.
        assertFalse(Domains.isLookalike("csusb.edu", "csusm.edu"));
        assertFalse(Domains.isLookalike("csus.edu", "csusm.edu"));
        assertFalse(Domains.isLookalike("csun.edu", "csusm.edu"));
        // Vendors that give the school its own subdomain.
        assertFalse(Domains.isLookalike("csusm.instructure.com", "csusm.edu"));
        assertFalse(Domains.isLookalike("csusm.zoom.us", "csusm.edu"));
        assertFalse(Domains.isLookalike("example.com", "csusm.edu"));
        assertFalse(Domains.isLookalike("192.168.0.1", "csusm.edu"));
    }

    @Test
    void shortTrustedNamesAreOnlyMatchedExactly() {
        // "ups" is too short: "cups.com" or "ups-store.com" would match by accident.
        assertFalse(Domains.isLookalike("cups.com", "ups.com"));
        assertTrue(Domains.isLookalike("ups.com.track-parcel.xyz", "ups.com"));
    }
}
