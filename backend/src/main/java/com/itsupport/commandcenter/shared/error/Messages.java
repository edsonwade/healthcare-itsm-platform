package com.itsupport.commandcenter.shared.error;

import java.util.Objects;
import java.util.ResourceBundle;

/**
 * The texts of {@code messages.properties}. Every exception thrown on purpose takes a code from
 * that file, so the cause can be found from the code and texts live in one place.
 *
 * <p>Placeholders are {@code {0}}, {@code {1}}, replaced as they are (no locale formatting). A
 * code that is not in the file is returned unchanged; {@code ErrorHandlingRulesTest} fails the
 * build when the source uses such a code.
 */
public final class Messages {

    private static final ResourceBundle BUNDLE = ResourceBundle.getBundle("messages");

    private Messages() {
    }

    public static String get(String code, Object... args) {
        Objects.requireNonNull(code, "code");
        if (!BUNDLE.containsKey(code)) {
            return code;
        }
        String text = BUNDLE.getString(code);
        for (int i = 0; i < args.length; i++) {
            text = text.replace("{" + i + "}", String.valueOf(args[i]));
        }
        return text;
    }
}
