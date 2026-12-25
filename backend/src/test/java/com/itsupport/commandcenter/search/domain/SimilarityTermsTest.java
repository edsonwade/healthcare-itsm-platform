package com.itsupport.commandcenter.search.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class SimilarityTermsTest {

    @Test
    void shouldTakeTheTellingWordsOfTheSubjectThenOfTheErrorMessage() {
        assertThat(SimilarityTerms.of("The VPN (client) drops for Ana", "Code: ERR_TUNNEL_CLOSED, on srv01.local!"))
                .containsExactly("VPN", "client", "drops", "Ana", "Code", "ERR_TUNNEL_CLOSED", "srv01.local");
        assertThat(SimilarityTerms.of("A impressora não imprime para a receção", null))
                .containsExactly("impressora", "imprime", "receção");
    }

    @Test
    void shouldKeepAWordOnceWhateverItsCase() {
        assertThat(SimilarityTerms.of("Printer PRINTER", "printer jam")).containsExactly("Printer", "jam");
    }

    @Test
    void shouldFindNothingInEmptyOrMeaninglessText() {
        assertThat(SimilarityTerms.of("- ! ()", null)).isEmpty();
        assertThat(SimilarityTerms.of("it is not for you", " ")).isEmpty();
        assertThat(SimilarityTerms.of(null, null)).isEmpty();
    }

    @Test
    void shouldNeverHoldACharacterThatCouldEndTheQuoting() {
        assertThat(SimilarityTerms.of("one\"two} OR {three\u0000four", null))
                .containsExactly("one", "two", "three", "four");
    }

    @Test
    void shouldLimitTheWordsOfEachField() {
        String stackTrace = IntStream.range(0, 500).mapToObj(i -> "frame" + i).collect(Collectors.joining(" "));

        assertThat(SimilarityTerms.of("Printer " + "x".repeat(200), stackTrace))
                .hasSize(1 + SimilarityTerms.MAX_PER_FIELD).startsWith("Printer", "frame0").endsWith("frame7");
        assertThat(SimilarityTerms.of(stackTrace, "last")).hasSize(SimilarityTerms.MAX_PER_FIELD + 1).endsWith("last");
    }
}
