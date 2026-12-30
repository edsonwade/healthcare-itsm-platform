package com.itsupport.commandcenter.ticket.application.command;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Registers a ticket. Quick mode needs only the first four fields (APPLICATION_ARCHITECTURE.md §4);
 * the rest are optional ({@code tagIds} null or empty for none).
 */
public record RegisterTicketCommand(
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

    /** Quick registration: reference, subject, priority and received time only. */
    public static RegisterTicketCommand quick(String easyVistaReference, String subject, String priorityCode,
            Instant receivedAt) {
        return new RegisterTicketCommand(easyVistaReference, subject, priorityCode, receivedAt,
                null, null, null, null, null, List.of(), null, null);
    }
}
