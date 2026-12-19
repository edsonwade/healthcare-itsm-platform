package com.itsupport.commandcenter.ticket.application;

import com.itsupport.commandcenter.ticket.domain.TicketStatus;
import java.time.Instant;
import java.util.UUID;

/** One status history row; {@code previousStatus} is null for the registration row. */
public record TicketStatusHistoryView(
        UUID id,
        UUID ticketId,
        TicketStatus previousStatus,
        TicketStatus newStatus,
        Instant changedAt,
        String changedBy,
        String reason,
        String note) {
}
