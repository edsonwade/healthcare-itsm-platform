package com.itsupport.commandcenter.analytics.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;

class PerformancePeriodTest {

    @Test
    void shouldGoBackByWholeMonthsForWholeMonths() {
        assertThat(period("2026-03-01", "2026-03-31").previous(2))
                .containsExactly(period("2026-02-01", "2026-02-28"), period("2026-01-01", "2026-01-31"));
        assertThat(period("2026-01-01", "2026-03-31").previous(1))
                .containsExactly(period("2025-10-01", "2025-12-31"));
    }

    @Test
    void shouldGoBackByTheSameNumberOfDaysOtherwise() {
        assertThat(period("2026-12-14", "2026-12-20").previous(2))
                .containsExactly(period("2026-12-07", "2026-12-13"), period("2026-11-30", "2026-12-06"));
        assertThat(period("2026-12-01", "2026-12-10").previous(1))
                .containsExactly(period("2026-11-21", "2026-11-30"));
    }

    @Test
    void shouldCoverBothDaysInTheGivenZone() {
        ZoneId lisbon = ZoneId.of("Europe/Lisbon");
        PerformancePeriod clockChange = period("2026-03-29", "2026-03-29");

        assertThat(clockChange.startsAt(lisbon)).isEqualTo(Instant.parse("2026-03-29T00:00:00Z"));
        assertThat(clockChange.endsAt(lisbon)).isEqualTo(Instant.parse("2026-03-29T23:00:00Z"));
    }

    @Test
    void shouldRejectAnEndBeforeTheStart() {
        assertThatThrownBy(() -> period("2026-12-02", "2026-12-01")).isInstanceOf(IllegalArgumentException.class);
    }

    private static PerformancePeriod period(String from, String to) {
        return new PerformancePeriod(LocalDate.parse(from), LocalDate.parse(to));
    }
}
