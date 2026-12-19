package com.itsupport.commandcenter.analytics.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.itsupport.commandcenter.analytics.application.DashboardReadPort.ResolutionRow;
import com.itsupport.commandcenter.analytics.application.DashboardReadPort.SlaRiskRow;
import com.itsupport.commandcenter.analytics.application.DashboardReadPort.TicketRow;
import com.itsupport.commandcenter.analytics.application.DashboardView.CommonProblem;
import com.itsupport.commandcenter.analytics.application.DashboardView.FrequentSolution;
import com.itsupport.commandcenter.analytics.application.DashboardView.MonthlyActivity;
import com.itsupport.commandcenter.analytics.application.DashboardView.SlaRisk;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DashboardCalculatorTest {

    private static final Instant T0 = Instant.parse("2026-11-10T09:00:00Z");

    @Test
    void shouldReturnZerosAndNullsWhenThereIsNoData() {
        assertThat(DashboardCalculator.ticketCounts(List.of()))
                .isEqualTo(new DashboardView.TicketCounts(0, 0, 0, 0, 0));
        assertThat(DashboardCalculator.slaSummary(List.of(), List.of()))
                .isEqualTo(new DashboardView.SlaSummary(0, 0, 0, 0, 0, null));
        assertThat(DashboardCalculator.resolutionSummary(List.of()))
                .isEqualTo(new DashboardView.ResolutionSummary(0, null));
        assertThat(DashboardCalculator.slaRisks(List.of())).isEmpty();
        assertThat(DashboardCalculator.commonProblems(List.of())).isEmpty();
        assertThat(DashboardCalculator.frequentSolutions(List.of())).isEmpty();
    }

    @Test
    void shouldCountTicketsByCurrentStateAndArchivedResolvedAsResolved() {
        List<TicketRow> tickets = List.of(
                ticket("NEW", null, false), ticket("TO_DO", null, false), ticket("IN_PROGRESS", null, false),
                ticket("WAITING", null, false), ticket("RESOLVED", null, true), ticket("REOPENED", null, true),
                ticket("ARCHIVED", "RESOLVED", false), ticket("ARCHIVED", "WAITING", false));

        assertThat(DashboardCalculator.ticketCounts(tickets))
                .isEqualTo(new DashboardView.TicketCounts(8, 1, 2, 2, 3));
    }

    @Test
    void shouldCountCriticalAsApproachingAndComputeComplianceOverResolutionsWithAnSla() {
        List<SlaRiskRow> risks = List.of(risk("APPROACHING", T0), risk("CRITICAL", T0), risk("BREACHED", T0));
        List<ResolutionRow> resolutions = List.of(resolution("RESOLVED_WITHIN_SLA", 10, "a", T0),
                resolution("RESOLVED_WITHIN_SLA", 10, "a", T0), resolution("RESOLVED_OUTSIDE_SLA", 10, "a", T0),
                resolution("NOT_CONFIGURED", 10, "a", T0));

        assertThat(DashboardCalculator.slaSummary(risks, resolutions))
                .isEqualTo(new DashboardView.SlaSummary(2, 1, 1, 2, 1, new BigDecimal("66.7")));
    }

    @Test
    void shouldRoundPercentToOneDecimalHalfUp() {
        assertThat(DashboardCalculator.percent(1, 8)).isEqualByComparingTo("12.5");
        assertThat(DashboardCalculator.percent(1, 3)).isEqualByComparingTo("33.3");
        assertThat(DashboardCalculator.percent(0, 3)).isEqualByComparingTo("0.0");
        assertThat(DashboardCalculator.percent(3, 3)).isEqualByComparingTo("100.0");
        assertThat(DashboardCalculator.percent(0, 0)).isNull();
    }

    @Test
    void shouldAverageCalendarSecondsRoundedHalfUp() {
        List<ResolutionRow> resolutions = List.of(resolution("NOT_CONFIGURED", 1, "a", T0),
                resolution("NOT_CONFIGURED", 2, "a", T0));

        assertThat(DashboardCalculator.resolutionSummary(resolutions))
                .isEqualTo(new DashboardView.ResolutionSummary(2, 2L));
    }

    @Test
    void shouldBucketMonthsInTheUserZoneAndKeepEmptyMonths() {
        ZoneId honolulu = ZoneId.of("Pacific/Honolulu");
        // 2026-12-01T05:00Z is still 30 November in Honolulu (UTC-10).
        List<TicketRow> tickets = List.of(ticketAt(Instant.parse("2026-12-01T05:00:00Z")),
                ticketAt(Instant.parse("2026-12-01T12:00:00Z")), ticketAt(Instant.parse("2026-05-01T00:00:00Z")));
        List<ResolutionRow> resolutions = List.of(resolution("NOT_CONFIGURED", 1, "a",
                Instant.parse("2026-10-15T00:00:00Z")));

        List<MonthlyActivity> months = DashboardCalculator.monthlyActivity(tickets, resolutions,
                YearMonth.of(2026, 10), YearMonth.of(2026, 12), honolulu);

        assertThat(months).containsExactly(
                new MonthlyActivity(YearMonth.of(2026, 10), 0, 1),
                new MonthlyActivity(YearMonth.of(2026, 11), 1, 0),
                new MonthlyActivity(YearMonth.of(2026, 12), 1, 0));
    }

    @Test
    void shouldListRisksByEarliestDeadlineWithNoDeadlineLastAndAtMostTen() {
        List<SlaRiskRow> risks = new ArrayList<>();
        risks.add(risk("CRITICAL", null));
        for (int i = 11; i >= 0; i--) {
            risks.add(risk("APPROACHING", T0.plusSeconds(i)));
        }

        List<SlaRisk> listed = DashboardCalculator.slaRisks(risks);

        assertThat(listed).hasSize(DashboardCalculator.SLA_RISK_LIMIT);
        assertThat(listed).extracting(SlaRisk::deadlineAt).isSorted().doesNotContainNull();
        assertThat(listed.get(0).deadlineAt()).isEqualTo(T0);
    }

    @Test
    void shouldRankProblemsByCountThenLabelAndSkipTicketsWithoutCategory() {
        List<TicketRow> tickets = List.of(
                categorized("Network", "VPN"), categorized("Network", "VPN"),
                categorized("Hardware", null), categorized("Hardware", null), categorized("Hardware", null),
                categorized("Access", null), categorized("Network", null), categorized(null, null));

        assertThat(DashboardCalculator.commonProblems(tickets)).containsExactly(
                new CommonProblem("Hardware", null, 3),
                new CommonProblem("Network", "VPN", 2),
                new CommonProblem("Access", null, 1),
                new CommonProblem("Network", null, 1));
    }

    @Test
    void shouldKeepOnlyTheTopFiveRankedEntries() {
        List<TicketRow> tickets = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            tickets.add(categorized("Category " + i, null));
        }
        assertThat(DashboardCalculator.commonProblems(tickets)).hasSize(DashboardCalculator.RANKED_LIMIT);
    }

    @Test
    void shouldGroupSolutionsIgnoringCaseAndSpacingAndShowTheMostRecentWording() {
        List<ResolutionRow> resolutions = List.of(
                resolution("NOT_CONFIGURED", 1, "  replaced   CABLE ", Instant.parse("2026-11-01T00:00:00Z")),
                resolution("NOT_CONFIGURED", 1, "Replaced cable", Instant.parse("2026-12-01T00:00:00Z")),
                resolution("NOT_CONFIGURED", 1, "replaced cable", Instant.parse("2026-10-01T00:00:00Z")),
                resolution("NOT_CONFIGURED", 1, "Restarted VPN client", T0),
                resolution("NOT_CONFIGURED", 1, "   ", T0));

        assertThat(DashboardCalculator.frequentSolutions(resolutions)).containsExactly(
                new FrequentSolution("Replaced cable", 3),
                new FrequentSolution("Restarted VPN client", 1));
    }

    private static TicketRow ticket(String status, String beforeArchive, boolean reopened) {
        return new TicketRow(status, beforeArchive, T0, reopened, null, null);
    }

    private static TicketRow ticketAt(Instant receivedAt) {
        return new TicketRow("NEW", null, receivedAt, false, null, null);
    }

    private static TicketRow categorized(String category, String subcategory) {
        return new TicketRow("NEW", null, T0, false, category, subcategory);
    }

    private static SlaRiskRow risk(String state, Instant deadline) {
        return new SlaRiskRow(UUID.randomUUID(), "EV-" + UUID.randomUUID(), "subject", "P1", state, deadline);
    }

    private static ResolutionRow resolution(String outcome, long seconds, String summary, Instant at) {
        return new ResolutionRow(at.atOffset(ZoneOffset.UTC).toInstant(), seconds, outcome, summary);
    }
}
