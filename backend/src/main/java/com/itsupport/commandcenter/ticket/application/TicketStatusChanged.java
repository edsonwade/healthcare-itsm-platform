package com.itsupport.commandcenter.ticket.application;

import com.itsupport.commandcenter.ticket.domain.TicketStatus;
import java.time.Instant;
import java.util.UUID;

/**
 * Published for every transition, including archive and unarchive, inside the changing
 * transaction (BACKEND_ARCHITECTURE.md §4). {@code historyId} is the matching
 * {@code ticket_status_history} row.
 */
public record TicketStatusChanged(UUID ticketId, UUID historyId, TicketStatus from, TicketStatus to, String reason,
        Instant at) {
}
