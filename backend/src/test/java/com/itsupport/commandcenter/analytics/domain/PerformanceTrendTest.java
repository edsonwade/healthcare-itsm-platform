package com.itsupport.commandcenter.analytics.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class PerformanceTrendTest {

    @Test
    void shouldFallWhenTheValuesDeteriorateAndRiseWhenTheyImprove() {
        assertThat(trend("90", "80", "60", "50")).isEqualTo(PerformanceTrend.FALLING);
        assertThat(trend("50", "60", "80", "90")).isEqualTo(PerformanceTrend.RISING);
    }

    @Test
    void shouldFollowTheWholeSeriesNotOnlyItsLastStep() {
        assertThat(trend("90", "70", "50", "52")).isEqualTo(PerformanceTrend.FALLING);
        assertThat(trend("50", "70", "90", "88")).isEqualTo(PerformanceTrend.RISING);
    }

    @Test
    void shouldBeStableWithoutADirection() {
        assertThat(trend("70", "70.00", "70")).isEqualTo(PerformanceTrend.STABLE);
        assertThat(trend("70", "80", "70")).isEqualTo(PerformanceTrend.STABLE);
    }

    @Test
    void shouldSkipPeriodsWithoutAValueButKeepTheirPlace() {
        assertThat(trend("90", null, "60")).isEqualTo(PerformanceTrend.FALLING);
        // Side by side the three values rise; at places 0, 1 and 5 the line through them falls.
        assertThat(trend("70", "80", "72")).isEqualTo(PerformanceTrend.RISING);
        assertThat(trend("70", "80", null, null, null, "72")).isEqualTo(PerformanceTrend.FALLING);
    }

    @Test
    void shouldBeUnknownWithFewerThanTwoValues() {
        assertThat(PerformanceTrend.of(List.of())).isEqualTo(PerformanceTrend.UNKNOWN);
        assertThat(trend(null, "70", null)).isEqualTo(PerformanceTrend.UNKNOWN);
    }

    private static PerformanceTrend trend(String... values) {
        return PerformanceTrend.of(Arrays.stream(values).map(v -> v == null ? null : new BigDecimal(v)).toList());
    }
}
