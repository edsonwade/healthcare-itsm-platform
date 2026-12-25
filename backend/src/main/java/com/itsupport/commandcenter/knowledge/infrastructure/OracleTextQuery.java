package com.itsupport.commandcenter.knowledge.infrastructure;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Translates what a user types into an Oracle Text {@code CONTAINS} expression with the meaning
 * PostgreSQL's {@code websearch_to_tsquery} gives it: every word must match, {@code "quoted words"}
 * are a phrase, {@code or} separates alternatives and a leading {@code -} excludes.
 *
 * <p>Each term goes inside braces, where Oracle Text takes operators, wildcards and reserved words
 * literally; braces in the input are removed, so no input can end the escape or raise a syntax
 * error. {@code NOT} needs something to subtract from: an alternative made only of exclusions is
 * dropped (PostgreSQL would return every other article).
 */
final class OracleTextQuery {

    private static final Pattern TERM = Pattern.compile("(-?)\"([^\"]*)\"?|(\\S+)");

    private OracleTextQuery() {
    }

    /** Empty when the text holds nothing to search for. */
    static Optional<String> from(String text) {
        List<String> alternatives = new ArrayList<>();
        List<String> wanted = new ArrayList<>();
        List<String> excluded = new ArrayList<>();
        Matcher terms = TERM.matcher(text);
        while (terms.find()) {
            String word = terms.group(3);
            if (word == null) {
                add(terms.group(2), terms.group(1).isEmpty() ? wanted : excluded);
            } else if (word.equalsIgnoreCase("or")) {
                close(alternatives, wanted, excluded);
            } else if (word.startsWith("-")) {
                add(word.substring(1), excluded);
            } else {
                add(word, wanted);
            }
        }
        close(alternatives, wanted, excluded);
        return alternatives.isEmpty() ? Optional.empty() : Optional.of(String.join(" OR ", alternatives));
    }

    private static void add(String term, List<String> terms) {
        String literal = term.replaceAll("[{}\"]", " ").strip();
        if (literal.codePoints().anyMatch(Character::isLetterOrDigit)) {
            terms.add("{" + literal + "}");
        }
    }

    private static void close(List<String> alternatives, List<String> wanted, List<String> excluded) {
        if (!wanted.isEmpty()) {
            String all = "(" + String.join(" AND ", wanted) + ")";
            alternatives.add(excluded.isEmpty() ? all
                    : "(" + all + excluded.stream().map(term -> " NOT " + term).collect(Collectors.joining()) + ")");
        }
        wanted.clear();
        excluded.clear();
    }
}
