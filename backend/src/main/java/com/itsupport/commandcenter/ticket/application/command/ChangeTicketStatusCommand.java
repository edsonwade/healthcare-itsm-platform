package com.itsupport.commandcenter.ticket.application.command;

import com.itsupport.commandcenter.ticket.domain.TicketStatus;
import java.util.UUID;

/**
 * Moves a ticket to {@code target}. {@code expectedVersion} is the version the caller read
 * (concurrent Kanban moves → 409). {@code reason} is required when the target is REOPENED.
 */
public record ChangeTicketStatusCommand(UUID ticketId, long expectedVersion, TicketStatus target, String reason,
        String note) {
}
