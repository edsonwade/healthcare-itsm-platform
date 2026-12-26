package com.itsupport.commandcenter.ticket.application;

import java.time.Instant;
import java.util.UUID;

/** One row of the ticket list; {@code favorite} is for the signed-in user. */
public record TicketSummaryView(
        UUID id,
        String easyVistaReference,
        String subject,
        String priorityCode,
        String status,
        UUID categoryId,
        UUID subcategoryId,
        Instant receivedAt,
        Instant updatedAt,
        boolean favorite,
        long version,
        String requesterName,
        TicketSourceView source) {
}
