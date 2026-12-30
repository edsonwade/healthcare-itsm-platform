package com.itsupport.commandcenter.ticket.application;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;

/**
 * Extracts proposed ticket values from pasted text by fixed local rules (regex). No external service
 * is called (TASK-054 AC-5). A value that is not found is left null, never guessed (AC-2).
 *
 * <p>Patterns are written to match both English and Portuguese labels commonly found in EasyVista
 * ticket emails and copy-pasted support messages (AC-4).
 */
@Service
public class TextExtractionService {

    private static final Pattern REFERENCE = Pattern.compile(
            "(?i)(?:ref(?:[eê]r[eê]ncia|erence)?|n[uú]mero|number|ticket)\\s*[:=#]?\\s*([A-Z]{1,5}[\\-#]?\\d{3,10})",
            Pattern.UNICODE_CHARACTER_CLASS);

    private static final Pattern REQUESTER = Pattern.compile(
            "(?i)(?:requerente|requester|solicitante|utilizador|user|nome|name|de|from)\\s*[:=]\\s*(.+)",
            Pattern.UNICODE_CHARACTER_CLASS);

    private static final Pattern APPLICATION = Pattern.compile(
            "(?i)(?:aplica[çc][ãa]o|application|app|sistema|system|software|programa|module|m[óo]dulo)\\s*[:=]\\s*(.+)",
            Pattern.UNICODE_CHARACTER_CLASS);

    private static final Pattern ERROR_MSG = Pattern.compile(
            "(?i)(?:erro|error|mensagem de erro|error message|exception|exce[çc][ãa]o|falha|failure)\\s*[:=]\\s*(.+)",
            Pattern.UNICODE_CHARACTER_CLASS);

    private static final Pattern STEPS = Pattern.compile(
            "(?i)(?:passos|steps|descri[çc][ãa]o|description|procedimento|procedure|como reproduzir|" +
                    "how to reproduce|reprodu[çc][ãa]o|reproduction)\\s*[:=]\\s*(.+)",
            Pattern.UNICODE_CHARACTER_CLASS | Pattern.DOTALL);

    /**
     * Extracts proposed values from free text. Every field that the patterns do not match is null.
     */
    public TextExtractionResult extract(String text) {
        if (text == null || text.isBlank()) {
            return new TextExtractionResult(null, null, null, null, null);
        }
        return new TextExtractionResult(
                firstMatch(REFERENCE, text),
                firstMatch(REQUESTER, text),
                firstMatch(APPLICATION, text),
                firstMatch(ERROR_MSG, text),
                firstMatch(STEPS, text));
    }

    private static String firstMatch(Pattern pattern, String text) {
        Matcher matcher = pattern.matcher(text);
        if (!matcher.find()) {
            return null;
        }
        String value = matcher.group(1).strip();
        if (value.isEmpty()) {
            return null;
        }
        int maxLen = 2000;
        return value.length() > maxLen ? value.substring(0, maxLen) : value;
    }
}
