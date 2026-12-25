package com.itsupport.commandcenter.importexport.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** TASK-046: no exported text may start as a formula, and an import gets the original back. */
class SpreadsheetTextTest {

    @ParameterizedTest
    @ValueSource(strings = {"=1+1", "+351 900", "-2", "@SUM(A1)", "\t=1", "\r=1", "\n=1", "'=1", "''@x"})
    void shouldPutAnApostropheBeforeAPossibleFormula(String text) {
        assertThat(SpreadsheetText.escape(text)).isEqualTo("'" + text);
        assertThat(SpreadsheetText.unescape(SpreadsheetText.escape(text))).isEqualTo(text);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "VPN", "a=b", "3-2", "ana@example.test", "'quoted'", "'"})
    void shouldLeaveOtherTextAlone(String text) {
        assertThat(SpreadsheetText.escape(text)).isEqualTo(text);
        assertThat(SpreadsheetText.unescape(text)).isEqualTo(text);
    }

    @Test
    void shouldTakeAwayOneApostropheOnly() {
        assertThat(SpreadsheetText.unescape("''=1")).isEqualTo("'=1");
    }
}
