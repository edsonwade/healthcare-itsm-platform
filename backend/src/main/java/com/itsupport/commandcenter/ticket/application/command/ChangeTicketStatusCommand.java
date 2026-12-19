package com.itsupport.commandcenter.ticket.application.command;

import com.itsupport.commandcenter.ticket.domain.TicketStatus;
import java.util.UUID;

/**
 * Moves a ticket to {@code target}. {@code expectedVersion} is the version the caller read
 * (concurrent Kanban moves → 409). {@code reason} is required when the target is REOPENED.
 */
public record ChangeTicketStatusCommand(UUID ticketId, long expectedVersion, TicketStatus target, String reason,
        String note) {

    /**
     * For callers that hold the status as its name (the web layer).
     *
     * @throws IllegalArgumentException when {@code targetName} is not a {@link TicketStatus} name
     */
    public static ChangeTicketStatusCommand of(UUID ticketId, long expectedVersion, String targetName, String reason,
            String note) {
        return new ChangeTicketStatusCommand(ticketId, expectedVersion, TicketStatus.valueOf(targetName), reason,
                note);
    }
}
