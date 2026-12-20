package com.itsupport.commandcenter.sla.domain;

/**
 * Result of {@link SlaStateEvaluator#evaluate}.
 *
 * @param state           the SLA state
 * @param consumedSeconds counted seconds consumed (waiting excluded when the policy pauses the clock)
 * @param targetSeconds   the resolution target; {@code null} when not configured
 * @param remainingSeconds target minus consumed, negative = overdue amount; {@code null} when not configured
 * @param consumedPct     consumed as a whole percentage of the target (rounded down); {@code null} when not configured
 * @param paused          the clock is stopped (ticket in WAITING under a pausing policy)
 */
public record SlaEvaluation(SlaState state, long consumedSeconds, Long targetSeconds, Long remainingSeconds,
        Integer consumedPct, boolean paused) {
}
