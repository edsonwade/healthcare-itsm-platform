package com.itsupport.commandcenter.ticket.application;

import java.time.Instant;
import java.util.UUID;

/**
 * One status history row, statuses as {@code TicketStatus} names; {@code previousStatus} is null
 * for the registration row.
 */
public record TicketStatusHistoryView(
        UUID id,
        UUID ticketId,
        String previousStatus,
        String newStatus,
        Instant changedAt,
        String changedBy,
        String reason,
        String note) {
}
