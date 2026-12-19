package com.itsupport.commandcenter.ticket.domain;

import com.itsupport.commandcenter.shared.error.DomainRuleViolationException;

/**
 * The name the user gave an uploaded file, kept only to show it and to offer it again on download
 * (SECURITY_ARCHITECTURE.md §5: file names are never used as storage paths).
 *
 * <p>Even so, a name that could act as a path or fool a reader is refused rather than cleaned:
 * no folder separators or drive colons, no {@code ..} anywhere, no control or invisible
 * formatting characters (such as the right-to-left override that makes {@code evil\u202Efdp.exe}
 * read as {@code evilexe.pdf}), no characters Windows forbids in names, and an extension is
 * required.
 *
 * @param value the stripped name, at most {@value #MAX} characters
 */
public record AttachmentFileName(String value) {

    public static final int MAX = 255;

    private static final String WINDOWS_FORBIDDEN = "<>:\"/\\|?*";

    public AttachmentFileName {
        if (value == null || value.isBlank()) {
            throw new DomainRuleViolationException("The file name is required.");
        }
        value = value.strip();
        if (value.length() > MAX) {
            throw new DomainRuleViolationException("The file name must have at most " + MAX + " characters.");
        }
        if (value.contains("..") || value.equals(".")) {
            throw new DomainRuleViolationException("The file name must not be a path.");
        }
        value.codePoints().forEach(AttachmentFileName::requireAllowed);
        if (value.endsWith(".") || extensionOf(value).isEmpty()) {
            throw new DomainRuleViolationException("The file name needs an extension, such as report.pdf.");
        }
    }

    /** The part after the last dot, as typed. */
    public String extension() {
        return extensionOf(value);
    }

    private static String extensionOf(String name) {
        int dot = name.lastIndexOf('.');
        return dot <= 0 ? "" : name.substring(dot + 1);
    }

    private static void requireAllowed(int codePoint) {
        if (WINDOWS_FORBIDDEN.indexOf(codePoint) >= 0) {
            throw new DomainRuleViolationException(
                    "The file name must not be a path or contain any of < > : \" / \\ | ? *");
        }
        int type = Character.getType(codePoint);
        if (Character.isISOControl(codePoint) || type == Character.FORMAT || type == Character.LINE_SEPARATOR
                || type == Character.PARAGRAPH_SEPARATOR || type == Character.UNASSIGNED
                || type == Character.PRIVATE_USE || type == Character.SURROGATE) {
            throw new DomainRuleViolationException("The file name contains characters that are not allowed.");
        }
    }
}
