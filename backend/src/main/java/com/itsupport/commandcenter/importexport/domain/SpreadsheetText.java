package com.itsupport.commandcenter.importexport.domain;

import java.util.regex.Pattern;

/**
 * Text that a spreadsheet program could run as a formula (SECURITY_ARCHITECTURE.md: exports). An
 * apostrophe before an equals, plus, minus or at sign, a tab or a line break makes it plain text;
 * reading an exported file again takes that apostrophe away.
 */
public final class SpreadsheetText {

    /** Apostrophes already there count too, so that {@link #unescape} gives back exactly the original. */
    private static final Pattern FORMULA = Pattern.compile("^'*[=+\\-@\\t\\r\\n]");

    private SpreadsheetText() {
    }

    public static String escape(String text) {
        return FORMULA.matcher(text).find() ? "'" + text : text;
    }

    public static String unescape(String text) {
        return text.startsWith("'") && FORMULA.matcher(text).find() ? text.substring(1) : text;
    }
}
