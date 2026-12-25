package com.itsupport.commandcenter.importexport.infrastructure;

import com.itsupport.commandcenter.shared.error.DomainRuleViolationException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

/**
 * Decodes a text file: UTF-16 with a byte order mark, UTF-8, or else windows-1252, which is what
 * Windows programs write without saying so.
 */
final class FileText {

    private static final Charset WINDOWS = Charset.forName("windows-1252");

    private FileText() {
    }

    static String decode(byte[] content) {
        String text = text(content);
        String body = text.startsWith("\uFEFF") ? text.substring(1) : text;
        if (body.indexOf('\0') >= 0) {
            throw new DomainRuleViolationException("The file is not a text file.");
        }
        return body;
    }

    private static String text(byte[] content) {
        if (startsWith(content, 0xFF, 0xFE)) {
            return new String(content, StandardCharsets.UTF_16LE);
        }
        if (startsWith(content, 0xFE, 0xFF)) {
            return new String(content, StandardCharsets.UTF_16BE);
        }
        try {
            return StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(content)).toString();
        } catch (CharacterCodingException notUtf8) {
            return new String(content, WINDOWS);
        }
    }

    private static boolean startsWith(byte[] content, int first, int second) {
        return content.length >= 2 && (content[0] & 0xFF) == first && (content[1] & 0xFF) == second;
    }
}
