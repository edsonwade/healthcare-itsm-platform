package com.itsupport.commandcenter.resolution.application;

import java.time.Instant;
import java.util.UUID;

/** Read models of the reopened tickets page (Doc §3.7). */
public final class ReopenedTicketViews {

    private ReopenedTicketViews() {
    }

    /**
     * A ticket that was reopened at least once. "Previous" is the cycle before the latest reopening,
     * "current" the cycle that reopening opened.
     *
     * @param status                the ticket's current (personal) status
     * @param reopenCount           number of reopenings
     * @param previousCycle         {@code null} when the earlier cycle was never recorded
     * @param previousInvestigation newest investigation of the previous cycle, {@code null} for none
     * @param currentInvestigation  newest investigation of the current cycle, {@code null} for none
     */
    public record ReopenedTicketView(UUID ticketId, String easyVistaReference, String priorityCode, String status,
            OriginalProblem originalProblem, int reopenCount, String reopenReason, Instant reopenedAt,
            UUID currentCycleId, PreviousCycle previousCycle, InvestigationSummary previousInvestigation,
            InvestigationSummary currentInvestigation) {
    }

    /** The problem as registered. */
    public record OriginalProblem(String subject, String description, String errorMessage) {
    }

    /**
     * How the previous cycle ended.
     *
     * @param resolution the resolution in force (the newest correction), {@code null} for none
     * @param sla        its SLA performance, {@code null} when no SLA clock ran for it
     */
    public record PreviousCycle(UUID id, int cycleNumber, Instant openedAt, Instant closedAt,
            ResolutionSummary resolution, SlaPerformance sla) {
    }

    /** The resolution in force of a cycle. */
    public record ResolutionSummary(UUID id, String summary, String rootCause, String solution, Instant resolvedAt,
            String resolvedBy, long calendarSeconds) {
    }

    /**
     * Final SLA figures of a cycle, as the sla module stored them.
     *
     * @param state           NOT_CONFIGURED, RESOLVED_WITHIN_SLA or RESOLVED_OUTSIDE_SLA
     * @param targetSeconds   target of the policy version that governed the cycle, {@code null} for none
     * @param consumedSeconds time the SLA clock counted
     */
    public record SlaPerformance(String state, Long targetSeconds, Instant deadlineAt, long consumedSeconds,
            long waitingSeconds, Instant breachedAt) {
    }

    /** An investigation in short. */
    public record InvestigationSummary(UUID id, String title, String status, String findings, String rootCause,
            Instant startedAt, Instant completedAt) {
    }
}
