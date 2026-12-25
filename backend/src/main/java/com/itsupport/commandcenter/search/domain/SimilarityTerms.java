package com.itsupport.commandcenter.search.domain;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The words of a ticket worth looking for in older tickets: those of the subject, then those of the
 * error message, without the short and grammatical ones. The description is left out, because it is
 * mostly prose that any ticket could share.
 *
 * <p>Like the terms of {@link SearchText}, they never hold double quotes, braces or control
 * characters. A word keeps the punctuation inside it ({@code ERR_TUNNEL_CLOSED}, {@code srv01.local}).
 */
public final class SimilarityTerms {

    /** Taken from each of the two fields: the rest of a stack trace adds cost, not meaning. */
    static final int MAX_PER_FIELD = 8;
    private static final int MIN_LENGTH = 3;
    private static final int MAX_LENGTH = 80;

    /** Portuguese and English words of three letters or more that say nothing about a problem. */
    private static final Set<String> COMMON = Set.of(
            "aos", "até", "com", "como", "das", "dos", "ela", "ele", "eles", "elas", "entre", "essa", "esse", "esta",
            "está", "estão", "este", "foi", "isso", "isto", "já", "mais", "mas", "muito", "nas", "não", "nos", "num",
            "numa", "para", "pela", "pelo", "por", "porque", "quando", "que", "quem", "são", "sem", "ser", "seu",
            "sua", "sobre", "também", "tem", "têm", "uma", "umas", "uns",
            "about", "after", "and", "any", "are", "been", "but", "can", "cannot", "does", "for", "from", "had",
            "has", "have", "into", "its", "not", "off", "our", "out", "some", "that", "the", "their", "then",
            "there", "this", "was", "were", "when", "where", "which", "while", "will", "with", "you", "your");

    private SimilarityTerms() {
    }

    /** The distinct words, as written in the ticket; either text may be null. */
    public static List<String> of(String subject, String errorMessage) {
        Map<String, String> terms = new LinkedHashMap<>();
        collect(subject, terms);
        collect(errorMessage, terms);
        return new ArrayList<>(terms.values());
    }

    private static void collect(String text, Map<String, String> terms) {
        if (text == null) {
            return;
        }
        int taken = 0;
        for (String word : text.split("[\\s\\p{Cntrl}{}\"]+")) {
            String term = word.replaceAll("^[^\\p{L}\\p{N}]+|[^\\p{L}\\p{M}\\p{N}]+$", "");
            String key = term.toLowerCase(Locale.ROOT);
            if (term.length() < MIN_LENGTH || term.length() > MAX_LENGTH || COMMON.contains(key)
                    || terms.putIfAbsent(key, term) != null) {
                continue;
            }
            taken++;
            if (taken == MAX_PER_FIELD) {
                return;
            }
        }
    }
}
