package com.itsupport.commandcenter.sla.application;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * The SLA of a ticket for the live countdown (SLA_ARCHITECTURE.md §6–§7), computed at
 * {@code serverTime}.
 *
 * @param serverTime              the server's clock, so the client can correct its own
 * @param current                 the latest cycle (open, or the last resolved one); {@code null}
 *                                when no cycle was started
 * @param nextWorkingTransitionAt BUSINESS mode, open and not paused: when the clock next stops or
 *                                resumes; {@code null} otherwise
 * @param clockRunning            the current cycle is consuming SLA time at {@code serverTime}: open,
 *                                not paused and (BUSINESS) inside a working window. With it the
 *                                client knows whether {@code nextWorkingTransitionAt} stops or
 *                                resumes its countdown
 * @param previousCycles          earlier cycles, oldest first ("previous SLA performance")
 */
public record TicketSlaView(UUID ticketId, Instant serverTime, SlaTrackingView current, Instant nextWorkingTransitionAt,
        boolean clockRunning, List<SlaTrackingView> previousCycles) {
}
