package com.itsupport.commandcenter.analytics.application;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Read-only access to the rows the dashboard aggregates (SYSTEM_ARCHITECTURE.md §4: the dashboard
 * reads aggregates through read-optimized queries). Implemented by an infrastructure adapter.
 */
public interface DashboardReadPort {

    /**
     * Row filter shared by every ticket-based read.
     *
     * @param from lower bound (inclusive), or {@code null}
     * @param to upper bound (exclusive), or {@code null}
     * @param priorities priority codes to keep; empty keeps all
     */
    record Criteria(Instant from, Instant to, Set<String> priorities) {

        public Criteria {
            priorities = priorities == null ? Set.of() : Set.copyOf(priorities);
        }
    }

    /** One ticket received in the period. {@code reopened} is true when it has a cycle number above 1. */
    record TicketRow(String status, String statusBeforeArchive, Instant receivedAt, boolean reopened,
            String categoryName, String subcategoryName) {
    }

    /** One resolution that no later resolution supersedes. */
    record ResolutionRow(Instant resolvedAt, long calendarSeconds, String slaOutcome, String summary) {
    }

    /** One open resolution cycle in APPROACHING, CRITICAL or BREACHED state. */
    record SlaRiskRow(UUID ticketId, String easyvistaReference, String subject, String priorityCode,
            String slaState, Instant deadlineAt) {
    }

    /** One monthly snapshot of all analysts together (ADR-016). */
    record ScoreSnapshotRow(LocalDate periodStart, LocalDate periodEnd, BigDecimal overallScore,
            BigDecimal slaCompliancePct, Long avgResolutionSeconds, int resolvedCount, int reopenedCount,
            Instant computedAt) {
    }

    /** Tickets whose {@code received_at} is in the period and whose priority matches. */
    List<TicketRow> tickets(Criteria criteria);

    /** Effective resolutions whose {@code resolved_at} is in the period, for tickets whose priority matches. */
    List<ResolutionRow> effectiveResolutions(Criteria criteria);

    /**
     * Open cycles at risk for tickets received in the period whose priority matches and that are not
     * archived, earliest deadline first.
     */
    List<SlaRiskRow> openSlaRisks(Criteria criteria);

    /** Monthly snapshots whose period starts between the two dates (inclusive), oldest first. */
    List<ScoreSnapshotRow> monthlySnapshots(LocalDate firstPeriodStart, LocalDate lastPeriodStart);

    /** The most recent monthly snapshot whose period starts on or before the date. */
    Optional<ScoreSnapshotRow> latestMonthlySnapshot(LocalDate periodStartOnOrBefore);
}
