package com.itsupport.commandcenter.analytics.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.itsupport.commandcenter.analytics.application.PerformanceView.PeriodCount;
import com.itsupport.commandcenter.analytics.application.PerformanceView.PriorityCompliance;
import com.itsupport.commandcenter.analytics.application.PerformanceView.Quality;
import com.itsupport.commandcenter.analytics.application.PerformanceView.Resolution;
import com.itsupport.commandcenter.analytics.application.PerformanceView.Sla;
import com.itsupport.commandcenter.analytics.application.PerformanceView.Workload;
import com.itsupport.commandcenter.analytics.application.port.PerformanceReadPort.OpenTickets;
import com.itsupport.commandcenter.analytics.application.port.PerformanceReadPort.ResolvedCycle;
import com.itsupport.commandcenter.analytics.domain.PerformancePeriod;
import com.itsupport.commandcenter.analytics.domain.ScoreInputs;
import com.itsupport.commandcenter.analytics.domain.ScoreInputs.SlaTally;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** TASK-042: each figure of Doc §3.11 against values worked out by hand. */
class PerformanceCalculatorTest {

    private static final UUID A = UUID.randomUUID();
    private static final UUID B = UUID.randomUUID();
    private static final UUID C = UUID.randomUUID();
    private static final Instant END = Instant.parse("2026-12-01T00:00:00Z");
    private static final PerformancePeriod NOVEMBER =
            new PerformancePeriod(LocalDate.parse("2026-11-01"), LocalDate.parse("2026-11-30"));

    /** A resolved twice (reopened between), B late and reopened after the period, C without a policy. */
    private static final List<ResolvedCycle> CYCLES = List.of(
            cycle(A, 1, "P1", "2026-11-03T10:00:00Z", 100, "RESOLVED_WITHIN_SLA", 200L, "2026-11-04T00:00:00Z"),
            cycle(A, 2, "P1", "2026-11-05T10:00:00Z", 301, "RESOLVED_OUTSIDE_SLA", 200L, null),
            cycle(B, 1, "P3", "2026-11-30T23:30:00Z", 200, "RESOLVED_WITHIN_SLA", 200L, "2026-12-01T00:00:00Z"),
            cycle(C, 1, "P5", "2026-11-10T10:00:00Z", 1000, "NOT_CONFIGURED", null, null));

    @Test
    void shouldSummarizeResolutionTimes() {
        // Average 1601 / 4 = 400.25; median (200 + 301) / 2 = 250.5, rounded up.
        assertThat(PerformanceCalculator.resolution(CYCLES)).isEqualTo(new Resolution(3, 4, 400L, 251L, 100L, 2, 1));
        assertThat(PerformanceCalculator.resolution(List.of())).isEqualTo(new Resolution(0, 0, null, null, null, 0, 0));
    }

    @Test
    void shouldSummarizeTheSla() {
        List<OpenTickets> open = List.of(new OpenTickets("NEW", "BREACHED", 2), new OpenTickets("WAITING", "CRITICAL", 1),
                new OpenTickets("NEW", "APPROACHING", 3), new OpenTickets("NEW", null, 9));

        Sla sla = PerformanceCalculator.sla(CYCLES, Map.of("P1", 1L, "P2", 4L), open);

        assertThat(sla.compliancePct()).isEqualByComparingTo("66.67");
        assertThat(sla.breaches()).isEqualTo(5);
        assertThat(sla.openBreached()).isEqualTo(2);
        assertThat(sla.openApproaching()).isEqualTo(4);
        // (0.5 + 1.505 + 1) / 3
        assertThat(sla.averageConsumptionPct()).isEqualByComparingTo("100.17");
        assertThat(sla.byPriority()).containsExactly(
                new PriorityCompliance("P1", 1, 1, new BigDecimal("50.00")),
                new PriorityCompliance("P2", 0, 0, null),
                new PriorityCompliance("P3", 1, 0, new BigDecimal("100.00")),
                new PriorityCompliance("P4", 0, 0, null),
                new PriorityCompliance("P5", 0, 0, null));
    }

    @Test
    void shouldJudgeQualityByWhatHappenedBeforeThePeriodEnded() {
        Quality quality = PerformanceCalculator.quality(CYCLES, Set.of(A), List.of("VPN down", " vpn  DOWN ", "Printer",
                "VPN down"), END);

        // A reopened, of A, B and C. Three of four resolutions hold; two were a ticket's first.
        assertThat(quality).isEqualTo(new Quality(1, new BigDecimal("33.33"), 2, new BigDecimal("75.00"),
                new BigDecimal("50.00")));
        assertThat(PerformanceCalculator.quality(List.of(), Set.of(), List.of(), END))
                .isEqualTo(new Quality(0, null, 0, null, null));
    }

    @Test
    void shouldCountTheWorkloadAndTheResolutionsOfEachWeekAndMonth() {
        List<OpenTickets> open = List.of(new OpenTickets("NEW", null, 2), new OpenTickets("IN_PROGRESS", "BREACHED", 1),
                new OpenTickets("IN_PROGRESS", null, 1), new OpenTickets("WAITING", null, 3));

        Workload workload = PerformanceCalculator.workload(open, CYCLES, NOVEMBER, ZoneOffset.UTC);

        assertThat(workload.assigned()).isEqualTo(7);
        assertThat(workload.underInvestigation()).isEqualTo(2);
        assertThat(workload.waiting()).isEqualTo(3);
        assertThat(workload.resolvedPerWeek()).containsExactly(week("2026-10-26", 0), week("2026-11-02", 2),
                week("2026-11-09", 1), week("2026-11-16", 0), week("2026-11-23", 0), week("2026-11-30", 1));
        assertThat(workload.resolvedPerMonth()).containsExactly(week("2026-11-01", 4));
    }

    @Test
    void shouldReadTheDaysInTheGivenZone() {
        // 23:30 UTC on 30 November is already December in Madrid.
        PerformancePeriod december = new PerformancePeriod(LocalDate.parse("2026-12-01"), LocalDate.parse("2026-12-01"));

        assertThat(PerformanceCalculator.workload(List.of(), CYCLES.subList(2, 3), december, ZoneId.of("Europe/Madrid"))
                .resolvedPerMonth()).containsExactly(week("2026-12-01", 1));
    }

    @Test
    void shouldFeedTheScoreWithMetAndBreachedCycles() {
        ScoreInputs inputs = PerformanceCalculator.scoreInputs(CYCLES, Map.of("P1", 1L, "P2", 4L), Set.of(A),
                BigDecimal.TEN, END);

        assertThat(inputs.slaByPriority()).containsEntry("P1", new SlaTally(1, 1)).containsEntry("P2", new SlaTally(0, 4))
                .containsEntry("P3", new SlaTally(1, 0)).containsEntry("P5", new SlaTally(0, 0));
        assertThat(inputs.consumptionRatios()).usingElementComparator(BigDecimal::compareTo)
                .containsExactly(new BigDecimal("0.5"), new BigDecimal("1.505"), BigDecimal.ONE);
        assertThat(inputs.activeTickets()).isEqualTo(3);
        assertThat(inputs.reopenedTickets()).isEqualTo(1);
        assertThat(inputs.resolutions()).isEqualTo(4);
        assertThat(inputs.firstTimeResolutions()).isEqualTo(2);
        assertThat(inputs.baselineResolutions()).isEqualTo(BigDecimal.TEN);
    }

    private static PeriodCount week(String start, long count) {
        return new PeriodCount(LocalDate.parse(start), count);
    }

    private static ResolvedCycle cycle(UUID ticket, int number, String priority, String resolvedAt, long seconds,
            String outcome, Long target, String reopenedAt) {
        return new ResolvedCycle(ticket, number, priority, Instant.parse(resolvedAt), seconds, outcome, target, seconds,
                reopenedAt == null ? null : Instant.parse(reopenedAt));
    }
}
