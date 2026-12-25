package com.itsupport.commandcenter.search.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class SimilarityScoreTest {

    @Test
    void shouldGiveRarerWordsMorePoints() {
        List<Integer> points = SimilarityScore.wordPoints(List.of(1L, 20L, 5_000L));

        assertThat(points.get(0)).isGreaterThan(points.get(1));
        assertThat(points.get(1)).isGreaterThan(points.get(2));
        assertThat(points.get(2)).isPositive();
    }

    @Test
    void shouldShareOutTheSameTotalWhateverTheNumberOfWords() {
        for (List<Long> frequencies : List.of(List.of(7L), List.of(3L, 3L, 3L), List.of(1L, 40L, 900L, 0L))) {
            assertThat(SimilarityScore.wordPoints(frequencies).stream().mapToInt(Integer::intValue).sum())
                    .isBetween(SimilarityScore.WORDS - frequencies.size(), SimilarityScore.WORDS);
        }
    }

    @Test
    void shouldCountAnUnknownWordLikeTheRarestKnownOne() {
        assertThat(SimilarityScore.wordPoints(List.of(0L, 1L))).containsExactly(300_000, 300_000);
    }

    @Test
    void shouldAddUpToTheMaximumWhenEverythingIsShared() {
        assertThat(SimilarityScore.WORDS + SimilarityScore.SAME_CATEGORY + SimilarityScore.TAGS)
                .isEqualTo(SimilarityScore.MAX);
        assertThat(SimilarityScore.tagPoints(3) * 3).isEqualTo(SimilarityScore.TAGS);
        assertThat(SimilarityScore.tagPoints(0)).isZero();
    }
}
