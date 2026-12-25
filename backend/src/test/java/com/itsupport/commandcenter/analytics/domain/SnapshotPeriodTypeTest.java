package com.itsupport.commandcenter.analytics.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SnapshotPeriodTypeTest {

    @Test
    void shouldStartWeeksOnMondayAcrossTheYearEnd() {
        LocalDate start = SnapshotPeriodType.WEEK.startOf(LocalDate.parse("2027-01-03"));

        assertThat(start).isEqualTo("2026-12-28");
        assertThat(SnapshotPeriodType.WEEK.startOf(start)).isEqualTo(start);
        assertThat(SnapshotPeriodType.WEEK.periodFrom(start))
                .isEqualTo(new PerformancePeriod(start, LocalDate.parse("2027-01-03")));
        assertThat(SnapshotPeriodType.WEEK.plus(start, -1)).isEqualTo("2026-12-21");
    }

    @Test
    void shouldCoverWholeMonths() {
        LocalDate start = SnapshotPeriodType.MONTH.startOf(LocalDate.parse("2028-02-29"));

        assertThat(start).isEqualTo("2028-02-01");
        assertThat(SnapshotPeriodType.MONTH.periodFrom(start).to()).isEqualTo("2028-02-29");
        assertThat(SnapshotPeriodType.MONTH.plus(start, -2)).isEqualTo("2027-12-01");
    }

    @Test
    void shouldRefuseASnapshotThatDoesNotStartWithItsPeriod() {
        SnapshotFigures figures = new SnapshotFigures(1, 0, 0, null, null, null, null, null);

        assertThatThrownBy(() -> PerformanceSnapshot.create(UUID.randomUUID(), null, UUID.randomUUID(),
                SnapshotPeriodType.WEEK, LocalDate.parse("2026-12-01"), figures, BigDecimal.TEN, Map.of(),
                Instant.EPOCH)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void shouldKeepAComponentWithoutDataEmpty() {
        SnapshotFigures figures = new SnapshotFigures(1, 0, 0, null, null, null, null, null);

        PerformanceSnapshot snapshot = PerformanceSnapshot.create(UUID.randomUUID(), null, UUID.randomUUID(),
                SnapshotPeriodType.MONTH, LocalDate.parse("2026-12-01"), figures, BigDecimal.TEN,
                Map.of(ScoreComponent.SLA, BigDecimal.TEN), Instant.EPOCH);

        assertThat(snapshot.component(ScoreComponent.SLA)).isEqualTo(BigDecimal.TEN);
        assertThat(snapshot.component(ScoreComponent.WORKLOAD)).isNull();
        assertThat(snapshot.getPeriodEnd()).isEqualTo("2027-01-01");
        assertThat(snapshot.figures()).isEqualTo(figures);
    }
}
