package edu.csusm.mailfilter.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Flags attachment types commonly used to deliver malware or fake login pages. */
public final class AttachmentChecks {

    /** Files that run code when opened. */
    static final Set<String> EXECUTABLE = Set.of(
            "exe", "scr", "com", "pif", "bat", "cmd", "msi", "jar", "js", "jse", "vbs", "vbe",
            "wsf", "wsh", "hta", "ps1", "lnk", "reg", "cpl", "app", "dmg", "pkg", "apk"
    );

    /** Disk images and HTML/SVG files, often used to sneak past filters or show a fake login page. */
    static final Set<String> RISKY_CONTAINERS = Set.of(
            "iso", "img", "vhd", "vhdx", "html", "htm", "shtml", "xhtml", "svg"
    );

    /** Office files with macros enabled. */
    static final Set<String> MACRO_OFFICE = Set.of(
            "docm", "dotm", "xlsm", "xltm", "xlam", "pptm", "potm", "ppam", "sldm"
    );

    /** Extensions people expect to be harmless, used for "invoice.pdf.exe" tricks. */
    private static final Set<String> DECOY = Set.of(
            "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "jpg", "jpeg", "png", "gif", "csv", "rtf"
    );

    private AttachmentChecks() {
    }

    public static List<String> check(List<String> filenames) {
        List<String> reasons = new ArrayList<>();

        if (filenames == null) {
            return reasons;
        }

        for (String filename : filenames) {
            String reason = checkOne(filename);

            if (reason != null && !reasons.contains(reason)) {
                reasons.add(reason);
            }
        }

        return reasons;
    }

    static String checkOne(String filename) {
        if (filename == null || filename.isBlank()) {
            return null;
        }

        String name = filename.trim().toLowerCase(Locale.ROOT);
        String[] parts = name.split("\\.");

        if (parts.length < 2) {
            return null;
        }

        String ext = parts[parts.length - 1];
        String previous = parts.length >= 3 ? parts[parts.length - 2] : "";

        boolean dangerous = EXECUTABLE.contains(ext) || RISKY_CONTAINERS.contains(ext) || MACRO_OFFICE.contains(ext);

        if (dangerous && DECOY.contains(previous)) {
            return "Disguised attachment (looks like ." + previous + ", is ." + ext + "): " + filename;
        }

        if (EXECUTABLE.contains(ext)) {
            return "Executable attachment: " + filename;
        }

        if (RISKY_CONTAINERS.contains(ext)) {
            return "Risky attachment type (." + ext + "): " + filename;
        }

        if (MACRO_OFFICE.contains(ext)) {
            return "Macro-enabled Office attachment: " + filename;
        }

        return null;
    }
}
