package com.itsupport.commandcenter.analytics.application;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

/** Every Doc §3.1 dashboard figure for one set of filters. */
public record DashboardView(
        Filters filters,
        TicketCounts tickets,
        SlaSummary sla,
        ResolutionSummary resolution,
        List<MonthlyActivity> monthlyActivity,
        List<SlaRisk> slaRisks,
        List<CommonProblem> commonProblems,
        List<FrequentSolution> frequentSolutions,
        PerformanceScore performanceScore,
        List<TrendPoint> resolutionTrends) {

    /** The filters as applied, with the zone used to read the dates. */
    public record Filters(LocalDate from, LocalDate to, List<String> priorities, String timeZone) {
    }

    /**
     * Tickets received in the period.
     *
     * @param resolved currently RESOLVED, or archived from RESOLVED
     * @param reopened reopened at least once
     * @param pendingAction waiting for the analyst: NEW, TO_DO or REOPENED
     */
    public record TicketCounts(long total, long investigating, long resolved, long reopened, long pendingAction) {
    }

    /**
     * SLA figures. {@code approaching} counts open cycles in APPROACHING or CRITICAL state,
     * {@code critical} the CRITICAL part of them, {@code breached} open cycles in BREACHED state.
     * {@code compliancePct} = resolved within SLA / (resolved within + outside SLA) × 100,
     * {@code null} when no resolution had an SLA (SLA_ARCHITECTURE.md §9).
     */
    public record SlaSummary(long approaching, long critical, long breached, long resolvedWithinSla,
            long resolvedOutsideSla, BigDecimal compliancePct) {
    }

    /** Effective resolutions in the period; average of their calendar duration, {@code null} when none. */
    public record ResolutionSummary(long count, Long averageSeconds) {
    }

    /** Tickets received and resolutions recorded in one calendar month of the user's zone. */
    public record MonthlyActivity(YearMonth month, long received, long resolved) {
    }

    public record SlaRisk(UUID ticketId, String easyvistaReference, String subject, String priority,
            String slaState, Instant deadlineAt) {
    }

    /** A category (and subcategory, if any) and how many tickets of the period carry it. */
    public record CommonProblem(String category, String subcategory, long count) {
    }

    /** A resolution summary (case and spacing ignored) and how many resolutions used it. */
    public record FrequentSolution(String summary, long count) {
    }

    /** Latest monthly score snapshot (ADR-016); {@code null} on the dashboard until one exists. */
    public record PerformanceScore(LocalDate periodStart, LocalDate periodEnd, BigDecimal overallScore,
            Instant computedAt) {
    }

    public record TrendPoint(LocalDate periodStart, BigDecimal overallScore, BigDecimal slaCompliancePct,
            Long averageResolutionSeconds, int resolvedCount, int reopenedCount) {
    }
}
