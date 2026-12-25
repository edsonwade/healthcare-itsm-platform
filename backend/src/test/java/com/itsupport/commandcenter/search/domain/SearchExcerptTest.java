package com.itsupport.commandcenter.search.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class SearchExcerptTest {

    @Test
    void shouldReturnAShortTextWholeWithItsSpacingCollapsed() {
        assertThat(SearchExcerpt.of(List.of(" The VPN\n\n drops  hourly "), List.of("vpn")))
                .isEqualTo("The VPN drops hourly");
    }

    @Test
    void shouldCutAroundTheTermAtWordBoundaries() {
        String text = "before ".repeat(100) + "certificate expired " + "after ".repeat(100);

        String excerpt = SearchExcerpt.of(List.of(text), List.of("certificate"));

        assertThat(excerpt).startsWith("…before ").contains("before certificate expired after").endsWith(" after…");
        assertThat(excerpt.length()).isLessThanOrEqualTo(SearchExcerpt.MAX_LENGTH + 2);
    }

    @Test
    void shouldUseTheFirstTextHoldingATerm() {
        assertThat(SearchExcerpt.of(Arrays.asList(null, " ", "Nothing here", "Restart the spooler"),
                List.of("missing", "spooler"))).isEqualTo("Restart the spooler");
    }

    @Test
    void shouldFallBackToTheStartOfTheFirstTextWhenOnlyTheTitleMatched() {
        assertThat(SearchExcerpt.of(Arrays.asList(null, "First", "Second"), List.of("vpn"))).isEqualTo("First");
    }

    @Test
    void shouldBeNullWithoutText() {
        assertThat(SearchExcerpt.of(Arrays.asList(null, "  "), List.of("vpn"))).isNull();
    }

    @Test
    void shouldMatchWholeWordsInAnyCaseAndPhrasesAcrossPunctuation() {
        assertThat(SearchExcerpt.of(List.of("Substitution", "TI: ação"), List.of("ti"))).isEqualTo("TI: ação");
        assertThat(SearchExcerpt.of(List.of("Outro", "Sem AÇÃO"), List.of("ação"))).isEqualTo("Sem AÇÃO");
        assertThat(SearchExcerpt.of(List.of("Other", "Error: access, denied."), List.of("access denied")))
                .isEqualTo("Error: access, denied.");
        assertThat(SearchExcerpt.of(List.of("Other", "Path C:\\temp (x86)"), List.of("(x86)")))
                .isEqualTo("Path C:\\temp (x86)");
    }

    @Test
    void shouldCutTextWithoutSpacesWithoutSplittingACharacter() {
        String excerpt = SearchExcerpt.of(List.of("a" + "😀".repeat(300)), List.of("vpn"));

        assertThat(excerpt).endsWith("😀…");
        assertThat(excerpt.length()).isLessThanOrEqualTo(SearchExcerpt.MAX_LENGTH + 1);
    }
}
