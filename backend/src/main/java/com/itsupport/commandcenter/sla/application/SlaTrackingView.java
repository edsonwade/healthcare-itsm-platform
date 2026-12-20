package com.itsupport.commandcenter.sla.application;

import com.itsupport.commandcenter.sla.domain.SlaEvaluation;
import com.itsupport.commandcenter.sla.domain.SlaTracking;
import java.time.Instant;
import java.util.UUID;

/**
 * The SLA of one resolution cycle at an instant (SLA_ARCHITECTURE.md §6 fields).
 *
 * @param timingMode       {@code CALENDAR} or {@code BUSINESS}; {@code null} when not configured
 * @param remainingSeconds target minus consumed, negative = overdue; {@code null} when not configured
 * @param consumedPct      consumed % of the target; {@code null} when not configured
 */
public record SlaTrackingView(UUID id, UUID cycleId, UUID ticketId, UUID policyId, String state, String timingMode,
        Instant cycleStartedAt, Instant deadlineAt, Instant responseDeadlineAt, Instant firstResponseAt,
        Instant investigationStartedAt, Instant resolvedAt, long consumedSeconds, Long remainingSeconds,
        Integer consumedPct, boolean paused, long waitingSeconds, Instant breachedAt, Instant evaluatedAt) {

    static SlaTrackingView of(SlaTracking tracking, SlaEvaluation evaluation, String timingMode) {
        return new SlaTrackingView(tracking.getId(), tracking.getCycleId(), tracking.getTicketId(),
                tracking.getPolicyId(), tracking.getState().name(), timingMode, tracking.getCycleStartedAt(),
                tracking.getDeadlineAt(), tracking.getResponseDeadlineAt(), tracking.getFirstResponseAt(),
                tracking.getInvestigationStartedAt(), tracking.getResolvedAt(), tracking.getConsumedSeconds(),
                evaluation.remainingSeconds(), evaluation.consumedPct(), evaluation.paused(),
                tracking.getWaitingSeconds(), tracking.getBreachedAt(), tracking.getLastEvaluatedAt());
    }
}
