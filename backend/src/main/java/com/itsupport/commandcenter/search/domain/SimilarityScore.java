package com.itsupport.commandcenter.search.domain;

import java.util.List;

/**
 * How alike two tickets are (ADR-010: words, then category, then tags), in points out of
 * {@link #MAX}. Whole points add up to the same score on both database vendors, so equal cases are
 * equal and their order is stable.
 *
 * <p>A word counts more the fewer old tickets hold it: sharing {@code ERR_TUNNEL_CLOSED} says more
 * than sharing {@code printer}. Category and tags only move cases that share a word: alone they say
 * the tickets are of a kind, not that the problem is the same.
 */
public final class SimilarityScore {

    public static final int MAX = 1_000_000;
    /** Every word shared. */
    static final int WORDS = 600_000;
    /** Same subcategory, or same category when the ticket has no subcategory. */
    public static final int SAME_CATEGORY = 250_000;
    /** Same category, another subcategory. */
    public static final int RELATED_CATEGORY = 100_000;
    /** Every tag of the ticket shared. */
    static final int TAGS = 150_000;
    /** Below this a case is not shown: a common word or two out of many. */
    public static final int MINIMUM = 60_000;

    private SimilarityScore() {
    }

    /**
     * Points for each word.
     *
     * @param frequencies how many old tickets hold each word. One that none holds counts like one that
     *                    a single ticket does: it lowers every score alike.
     */
    public static List<Integer> wordPoints(List<Long> frequencies) {
        double total = frequencies.stream().mapToDouble(SimilarityScore::rarity).sum();
        return frequencies.stream().map(frequency -> (int) (WORDS * rarity(frequency) / total)).toList();
    }

    /** Points for each shared tag of a ticket with {@code tags} tags. */
    public static int tagPoints(int tags) {
        return tags == 0 ? 0 : TAGS / tags;
    }

    private static double rarity(long frequency) {
        return 1 / (1 + Math.log(Math.max(1, frequency)));
    }
}
