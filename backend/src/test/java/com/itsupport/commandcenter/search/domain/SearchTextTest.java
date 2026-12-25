package com.itsupport.commandcenter.search.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.itsupport.commandcenter.search.domain.SearchText.Alternative;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SearchTextTest {

    @Test
    void shouldRequireEveryWordAndKeepQuotedWordsTogether() {
        assertThat(alternatives("vpn \"access denied\" 809"))
                .containsExactly(new Alternative(List.of("vpn", "access denied", "809"), List.of()));
    }

    @Test
    void shouldSeparateAlternativesAndExclusions() {
        assertThat(alternatives("vpn -printer OR wifi -\"guest network\"")).containsExactly(
                new Alternative(List.of("vpn"), List.of("printer")),
                new Alternative(List.of("wifi"), List.of("guest network")));
    }

    @Test
    void shouldTakeAQuotedOrAsAWord() {
        assertThat(alternatives("this \"or\" that"))
                .containsExactly(new Alternative(List.of("this", "or", "that"), List.of()));
    }

    @Test
    void shouldDropAnAlternativeMadeOnlyOfExclusions() {
        assertThat(alternatives("vpn or -printer")).containsExactly(new Alternative(List.of("vpn"), List.of()));
    }

    @Test
    void shouldAcceptAnOpenQuoteAndAQuoteInsideAWord() {
        assertThat(alternatives("\"access denied")).containsExactly(
                new Alternative(List.of("access denied"), List.of()));
        assertThat(alternatives("vpn\"access denied\"")).containsExactly(
                new Alternative(List.of("vpn", "access denied"), List.of()));
    }

    @Test
    void shouldNeverLeaveBracesOrControlCharactersInATerm() {
        assertThat(alternatives("a} {b \"c\u0000d\"")).containsExactly(
                new Alternative(List.of("a", "b", "c d"), List.of()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "%", "\"", "\"\"", "-", "or", "or or", "-only", "{}", "& | !"})
    void shouldBeEmptyWhenThereIsNothingToSearchFor(String typed) {
        assertThat(SearchText.parse(typed)).isEmpty();
    }

    @Test
    void shouldListEachWantedTermOnce() {
        assertThat(SearchText.parse("vpn -printer or vpn wifi").orElseThrow().wantedTerms())
                .containsExactly("vpn", "wifi");
    }

    private static List<Alternative> alternatives(String typed) {
        return SearchText.parse(typed).orElseThrow().alternatives();
    }
}
