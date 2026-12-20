package com.itsupport.commandcenter.sla.domain;

/**
 * SLA state of one resolution cycle (SLA_ARCHITECTURE.md §5, sla-engine skill). Stored by name in
 * {@code sla_tracking.sla_state} ({@code ck_sla_tracking_state}).
 */
public enum SlaState {
    /** No active policy for the ticket's priority: no target is ever invented. */
    NOT_CONFIGURED,
    WITHIN_SLA,
    /** Consumed at least the policy's warning percentage of the target. */
    APPROACHING,
    /** Consumed at least the policy's critical percentage of the target. */
    CRITICAL,
    /** Open and consumed more than the target (equal to the target is still within). */
    BREACHED,
    RESOLVED_WITHIN_SLA,
    RESOLVED_OUTSIDE_SLA;

    public boolean isResolved() {
        return this == RESOLVED_WITHIN_SLA || this == RESOLVED_OUTSIDE_SLA;
    }
}
