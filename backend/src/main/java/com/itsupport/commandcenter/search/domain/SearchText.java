package com.itsupport.commandcenter.search.domain;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What the user typed in the search box, understood once for both database vendors: every word must
 * match, {@code "quoted words"} are a phrase, {@code or} separates alternatives and a leading
 * {@code -} excludes a word or a phrase.
 *
 * <p>Terms never hold double quotes, braces or control characters, so an adapter can quote them for
 * its full-text engine without escaping. An alternative made only of exclusions is dropped: it would
 * match nearly everything.
 */
public record SearchText(List<Alternative> alternatives) {

    private static final Pattern TERM = Pattern.compile("(-?)\"([^\"]*)\"?|([^\\s\"]+)");

    public SearchText {
        alternatives = List.copyOf(alternatives);
    }

    /** One side of an {@code or}: all of {@code wanted} and none of {@code excluded}; {@code wanted} is not empty. */
    public record Alternative(List<String> wanted, List<String> excluded) {

        public Alternative {
            wanted = List.copyOf(wanted);
            excluded = List.copyOf(excluded);
        }
    }

    /** Empty when the text holds nothing to search for. */
    public static Optional<SearchText> parse(String typed) {
        List<Alternative> alternatives = new ArrayList<>();
        List<String> wanted = new ArrayList<>();
        List<String> excluded = new ArrayList<>();
        Matcher terms = TERM.matcher(typed);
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
        return alternatives.isEmpty() ? Optional.empty() : Optional.of(new SearchText(alternatives));
    }

    /** Every word and phrase a match may hold, in the order typed. */
    public List<String> wantedTerms() {
        return alternatives.stream().flatMap(alternative -> alternative.wanted().stream()).distinct().toList();
    }

    private static void add(String term, List<String> terms) {
        String literal = term.replaceAll("[\\p{Cntrl}{}\"]", " ").strip();
        if (literal.codePoints().anyMatch(Character::isLetterOrDigit)) {
            terms.add(literal);
        }
    }

    private static void close(List<Alternative> alternatives, List<String> wanted, List<String> excluded) {
        if (!wanted.isEmpty()) {
            alternatives.add(new Alternative(wanted, excluded));
        }
        wanted.clear();
        excluded.clear();
    }
}
