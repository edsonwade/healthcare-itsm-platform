package com.itsupport.commandcenter.ticket.domain;

import com.itsupport.commandcenter.shared.error.DomainRuleViolationException;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Who changed a ticket's status, when, and why: the data of one {@code ticket_status_history}
 * row besides the two states. {@code reason} and {@code note} are optional (blank becomes null);
 * {@code actor} is the signed-in user's id, or {@code system}.
 */
public record StatusChange(UUID historyId, Instant at, String actor, String reason, String note) {

    public StatusChange {
        Objects.requireNonNull(historyId, "historyId");
        Objects.requireNonNull(at, "at");
        actor = Ticket.optionalText(actor, TicketStatusHistory.ACTOR_MAX, "actor");
        if (actor == null) {
            throw new DomainRuleViolationException("The actor of a status change is required.");
        }
        reason = Ticket.optionalText(reason, TicketStatusHistory.REASON_MAX, "reason");
        note = Ticket.optionalText(note, TicketStatusHistory.NOTE_MAX, "note");
    }
}
