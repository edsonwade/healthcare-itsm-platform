package com.itsupport.commandcenter.analytics.application.port;

import com.itsupport.commandcenter.analytics.application.query.PerformanceQuery.ResolutionStatus;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * The rows behind the performance figures. Only selections happen in the database; every formula is
 * in the analytics application and domain classes. Bounds are {@code from} included, {@code to} not.
 */
public interface PerformanceReadPort {

    /** Which tickets count. {@code null} or empty keeps all. */
    record TicketFilter(Set<String> priorities, UUID analystId, UUID categoryId, ResolutionStatus resolutionStatus) {

        public TicketFilter {
            priorities = priorities == null ? Set.of() : Set.copyOf(priorities);
        }
    }

    /**
     * A cycle resolved in the period, with its resolution in force.
     *
     * @param slaOutcome      RESOLVED_WITHIN_SLA, RESOLVED_OUTSIDE_SLA or NOT_CONFIGURED
     * @param targetSeconds   SLA target of the policy version it ran under, {@code null} for none
     * @param consumedSeconds time its SLA clock counted, {@code null} without a clock
     * @param reopenedAt      when the ticket was next reopened, {@code null} for never
     */
    record ResolvedCycle(UUID ticketId, int cycleNumber, String priorityCode, Instant resolvedAt,
            long calendarSeconds, String slaOutcome, Long targetSeconds, Long consumedSeconds, Instant reopenedAt) {
    }

    /**
     * Tickets that are open now, counted by status and SLA state.
     *
     * @param slaState {@code null} when no SLA clock runs
     */
    record OpenTickets(String status, String slaState, long count) {
    }

    List<ResolvedCycle> resolvedCycles(TicketFilter filter, Instant from, Instant to);

    long countResolvedCycles(TicketFilter filter, Instant from, Instant to);

    /** Cycles that breached their SLA in the period, resolved since or not, by priority code. */
    Map<String, Long> breaches(TicketFilter filter, Instant from, Instant to);

    Set<UUID> reopenedTickets(TicketFilter filter, Instant from, Instant to);

    /** Subject of every ticket received in the period. */
    List<String> receivedSubjects(TicketFilter filter, Instant from, Instant to);

    /** Tickets neither resolved nor archived now. */
    List<OpenTickets> openTickets(TicketFilter filter);

    /** Every analyst, inactive ones too: they may have worked in a period that is not stored yet. */
    List<UUID> analystIds();

    /** The analyst linked to a user account. */
    Optional<UUID> analystOfUser(UUID userId);
}
