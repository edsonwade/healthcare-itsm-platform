package com.itsupport.commandcenter.analytics.api.dto;

import com.itsupport.commandcenter.analytics.application.DashboardView;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** {@code GET /api/v1/dashboard}: every Doc §3.1 figure for the applied filters. */
public record DashboardResponse(
        Filters filters,
        Tickets tickets,
        Sla sla,
        Resolution resolution,
        @Schema(description = "One entry per month of the period in the user's zone, at most 24")
        List<MonthlyActivity> monthlyActivity,
        @Schema(description = "Open cycles approaching, critical or breached, earliest deadline first, at most 10")
        List<SlaRisk> slaRisks,
        @Schema(description = "Most frequent category/subcategory of the tickets received, at most 5")
        List<CommonProblem> commonProblems,
        @Schema(description = "Most frequent resolution summaries, case and spacing ignored, at most 5")
        List<FrequentSolution> frequentSolutions,
        @Schema(description = "Latest monthly score snapshot (all priorities); null until one exists",
                nullable = true)
        PerformanceScore performanceScore,
        @Schema(description = "Monthly score snapshots of the period (all priorities); empty until they exist")
        List<TrendPoint> resolutionTrends) {

    public record Filters(LocalDate from, LocalDate to, List<String> priorities, String timeZone) {
    }

    @Schema(description = "Tickets received in the period. resolved = RESOLVED or archived from RESOLVED; "
            + "reopened = reopened at least once; pendingAction = NEW, TO_DO or REOPENED")
    public record Tickets(long total, long investigating, long resolved, long reopened, long pendingAction) {
    }

    @Schema(description = "approaching = open cycles APPROACHING or CRITICAL (critical = the CRITICAL part); "
            + "compliancePct = within / (within + outside) x 100 over resolutions of the period, null when none")
    public record Sla(long approaching, long critical, long breached, long resolvedWithinSla,
            long resolvedOutsideSla, BigDecimal compliancePct) {
    }

    @Schema(description = "Effective (not superseded) resolutions recorded in the period; "
            + "averageSeconds is their mean calendar duration, null when none")
    public record Resolution(long count, Long averageSeconds) {
    }

    public record MonthlyActivity(@Schema(example = "2026-12") String month, long received, long resolved) {
    }

    public record SlaRisk(UUID ticketId, String easyvistaReference, String subject, String priority,
            String slaState, Instant deadlineAt) {
    }

    public record CommonProblem(String category, String subcategory, long count) {
    }

    public record FrequentSolution(String summary, long count) {
    }

    public record PerformanceScore(LocalDate periodStart, LocalDate periodEnd, BigDecimal overallScore,
            Instant computedAt) {
    }

    public record TrendPoint(LocalDate periodStart, BigDecimal overallScore, BigDecimal slaCompliancePct,
            Long averageResolutionSeconds, int resolvedCount, int reopenedCount) {
    }

    public static DashboardResponse from(DashboardView view) {
        DashboardView.Filters f = view.filters();
        DashboardView.TicketCounts t = view.tickets();
        DashboardView.SlaSummary s = view.sla();
        DashboardView.PerformanceScore score = view.performanceScore();
        return new DashboardResponse(
                new Filters(f.from(), f.to(), f.priorities(), f.timeZone()),
                new Tickets(t.total(), t.investigating(), t.resolved(), t.reopened(), t.pendingAction()),
                new Sla(s.approaching(), s.critical(), s.breached(), s.resolvedWithinSla(), s.resolvedOutsideSla(),
                        s.compliancePct()),
                new Resolution(view.resolution().count(), view.resolution().averageSeconds()),
                view.monthlyActivity().stream()
                        .map(m -> new MonthlyActivity(m.month().toString(), m.received(), m.resolved()))
                        .toList(),
                view.slaRisks().stream()
                        .map(r -> new SlaRisk(r.ticketId(), r.easyvistaReference(), r.subject(), r.priority(),
                                r.slaState(), r.deadlineAt()))
                        .toList(),
                view.commonProblems().stream()
                        .map(p -> new CommonProblem(p.category(), p.subcategory(), p.count()))
                        .toList(),
                view.frequentSolutions().stream()
                        .map(p -> new FrequentSolution(p.summary(), p.count()))
                        .toList(),
                score == null ? null
                        : new PerformanceScore(score.periodStart(), score.periodEnd(), score.overallScore(),
                                score.computedAt()),
                view.resolutionTrends().stream()
                        .map(p -> new TrendPoint(p.periodStart(), p.overallScore(), p.slaCompliancePct(),
                                p.averageResolutionSeconds(), p.resolvedCount(), p.reopenedCount()))
                        .toList());
    }
}
