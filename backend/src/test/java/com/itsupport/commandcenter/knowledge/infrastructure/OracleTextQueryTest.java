package com.itsupport.commandcenter.knowledge.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class OracleTextQueryTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '`', value = {
        "vpn                      | ({vpn})",
        "vpn  drops               | ({vpn} AND {drops})",
        "\"vpn drops\" error      | ({vpn drops} AND {error})",
        "vpn -router              | (({vpn}) NOT {router})",
        "vpn -\"home router\" -x  | (({vpn}) NOT {home router} NOT {x})",
        "vpn or proxy error       | ({vpn}) OR ({proxy} AND {error})",
        "or vpn OR                | ({vpn})",
        "-router or vpn           | ({vpn})",
        "\"vpn drops              | ({vpn drops})",
        "10.0.0.1 VPN-client      | ({10.0.0.1} AND {VPN-client})",
        "near about and           | ({near} AND {about} AND {and})",
        "vpn & | ({vpn})",
    })
    void shouldTranslateWebSearchSyntax(String typed, String expected) {
        assertThat(OracleTextQuery.from(typed)).contains(expected);
    }

    @Test
    void shouldNotLetInputLeaveTheEscape() {
        assertThat(OracleTextQuery.from("a}) OR {b")).contains("({a )}) OR ({b})");
        assertThat(OracleTextQuery.from("50%")).contains("({50%})");
    }

    @ParameterizedTest
    @ValueSource(strings = {"-vpn", "or", "%", "\"\"", "{}", "& | !", "- -"})
    void shouldBeEmptyWithNothingToSearchFor(String typed) {
        assertThat(OracleTextQuery.from(typed)).isEmpty();
    }
}
