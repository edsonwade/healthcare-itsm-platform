package com.itsupport.commandcenter.sla.application;

import com.itsupport.commandcenter.shared.error.InvalidArgumentException;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Published when the stored SLA state of a cycle actually changes (BACKEND_ARCHITECTURE.md §9
 * {@code sla.state-changed}): never for an evaluation that keeps the state. Published inside the
 * transaction that stores the new state, so consumers that relay it ({@code AFTER_COMMIT}) only see
 * committed changes.
 *
 * @param from state before the change
 * @param to   state after the change
 * @param at   when the change was evaluated
 */
public record SlaStateChanged(UUID ticketId, UUID trackingId, UUID cycleId, String from, String to, Instant at) {

    public SlaStateChanged {
        Objects.requireNonNull(ticketId, "ticketId");
        Objects.requireNonNull(trackingId, "trackingId");
        Objects.requireNonNull(cycleId, "cycleId");
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
        Objects.requireNonNull(at, "at");
        if (from.equals(to)) {
            throw new InvalidArgumentException("sla.state.unchanged");
        }
    }
}
