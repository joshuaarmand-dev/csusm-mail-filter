package edu.csusm.mailfilter.model;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AnalysisTest {

    @Test
    void messagesAreGroupedIntoTheThreeMainTabs() {
        Analysis analysis = new Analysis();
        analysis.add(msg(Category.SAFE_GENERAL));
        analysis.add(msg(Category.SAFE_CANVAS));
        analysis.add(msg(Category.SAFE_TEAMS));
        analysis.add(msg(Category.UNFILTERED));
        analysis.add(msg(Category.SPAM));
        analysis.add(msg(Category.SPAM));
        analysis.add(msg(Category.UNSAFE));

        assertEquals(3, analysis.safe().size());
        assertEquals(1, analysis.unfiltered().size());
        assertEquals(3, analysis.unsafe().size());
        assertEquals(2, analysis.get(Category.SPAM).size());
        assertEquals(7, analysis.total());
    }

    @Test
    void fullNamesShowTheMainTabAndSubTab() {
        assertEquals("Safe / Canvas", Category.SAFE_CANVAS.fullName());
        assertEquals("Unsafe / Spam & promotions", Category.SPAM.fullName());
        assertEquals("Unfiltered", Category.UNFILTERED.fullName());
        assertEquals("Unsafe", Category.UNSAFE.fullName());
    }

    @Test
    void weakLinkReasonsAloneAreNotStrong() {
        assertFalse(new LinkScanResult(true, List.of("Redirector: bit.ly", "Risky TLD: .info")).hasStrongReason());
        assertTrue(new LinkScanResult(true, List.of("Redirector: bit.ly", "Link to a raw IP address: 1.2.3.4"))
                .hasStrongReason());
    }

    private static Msg msg(Category category) {
        Msg msg = new Msg("id", "s", "a@b.com", "", "https://x");
        msg.category = category;
        return msg;
    }
}
