package com.itsupport.commandcenter.ticket.application.command;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Full replacement of a ticket's editable fields, with the version the caller read. The status is
 * not here: it changes through transitions only.
 */
public record UpdateTicketCommand(
        UUID ticketId,
        long expectedVersion,
        String easyVistaReference,
        String subject,
        String priorityCode,
        Instant receivedAt,
        String description,
        String errorMessage,
        String requesterName,
        UUID categoryId,
        UUID subcategoryId,
        List<UUID> tagIds,
        String affectedApplication,
        String pastedText) {
}
