package com.itsupport.commandcenter.search.domain;

import java.util.List;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** The short piece of a match shown in the result list: plain text around the first searched term. */
public final class SearchExcerpt {

    static final int MAX_LENGTH = 240;
    /** Text kept before the term, so it is read in context. */
    private static final int LEAD = 60;
    private static final String MORE = "…";

    private SearchExcerpt() {
    }

    /**
     * The surroundings of the first term found, looking through {@code texts} in order; the start of
     * the first text when no term is in any of them (the match was in the title). Null without text.
     *
     * @param texts the text fields of the match, most telling first; elements may be null or blank
     * @param terms words and phrases, see {@link SearchText#wantedTerms()}
     */
    public static String of(List<String> texts, List<String> terms) {
        List<String> lines = texts.stream()
                .filter(Objects::nonNull)
                .map(text -> text.replaceAll("\\s+", " ").strip())
                .filter(text -> !text.isEmpty())
                .toList();
        if (lines.isEmpty()) {
            return null;
        }
        Pattern term = anyOf(terms);
        for (String line : lines) {
            Matcher found = term.matcher(line);
            if (found.find()) {
                return around(line, found.start());
            }
        }
        return around(lines.getFirst(), 0);
    }

    /** As the full-text engines see it: whole words, any case, and any punctuation between them. */
    private static Pattern anyOf(List<String> terms) {
        String any = terms.stream()
                .map(term -> Pattern.compile("[^\\p{L}\\p{M}\\p{N}]+").splitAsStream(term)
                        .filter(word -> !word.isEmpty())
                        .map(Pattern::quote)
                        .collect(Collectors.joining("[^\\p{L}\\p{M}\\p{N}]+")))
                .collect(Collectors.joining("|"));
        return Pattern.compile("(?<![\\p{L}\\p{M}\\p{N}])(?:" + any + ")(?![\\p{L}\\p{M}\\p{N}])",
                Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    }

    private static String around(String text, int position) {
        int start = Math.max(0, position - LEAD);
        if (start > 0) {
            int space = text.indexOf(' ', start);
            start = space >= 0 && space < position ? space + 1 : position;
        }
        int end = Math.min(text.length(), start + MAX_LENGTH);
        if (end < text.length()) {
            int space = text.lastIndexOf(' ', end);
            if (space > position) {
                end = space;
            } else if (Character.isHighSurrogate(text.charAt(end - 1))) {
                end--;
            }
        }
        return (start > 0 ? MORE : "") + text.substring(start, end) + (end < text.length() ? MORE : "");
    }
}
