package edu.csusm.mailfilter.service;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AttachmentChecksTest {

    @Test
    void executablesAreFlagged() {
        assertEquals("Executable attachment: setup.exe", AttachmentChecks.checkOne("setup.exe"));
        assertTrue(AttachmentChecks.checkOne("run.JS").startsWith("Executable attachment"));
    }

    @Test
    void disguisedExtensionsAreFlagged() {
        assertEquals("Disguised attachment (looks like .pdf, is .exe): Invoice.pdf.exe",
                AttachmentChecks.checkOne("Invoice.pdf.exe"));
        assertTrue(AttachmentChecks.checkOne("receipt.pdf.html").startsWith("Disguised attachment"));
    }

    @Test
    void htmlAndDiskImagesAreFlagged() {
        assertTrue(AttachmentChecks.checkOne("Secure_Message.html").startsWith("Risky attachment type (.html)"));
        assertTrue(AttachmentChecks.checkOne("documents.iso").startsWith("Risky attachment type (.iso)"));
    }

    @Test
    void macroOfficeFilesAreFlagged() {
        assertEquals("Macro-enabled Office attachment: budget.xlsm", AttachmentChecks.checkOne("budget.xlsm"));
    }

    @Test
    void ordinaryDocumentsAreFine() {
        assertNull(AttachmentChecks.checkOne("syllabus.pdf"));
        assertNull(AttachmentChecks.checkOne("essay.docx"));
        assertNull(AttachmentChecks.checkOne("photo.jpg"));
        assertNull(AttachmentChecks.checkOne("notes"));
        assertNull(AttachmentChecks.checkOne(""));
        assertNull(AttachmentChecks.checkOne(null));
    }

    @Test
    void sameReasonIsNotRepeated() {
        List<String> reasons = AttachmentChecks.check(List.of("a.exe", "a.exe", "ok.pdf"));

        assertEquals(List.of("Executable attachment: a.exe"), reasons);
    }
}
