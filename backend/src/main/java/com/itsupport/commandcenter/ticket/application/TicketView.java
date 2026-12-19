package com.itsupport.commandcenter.ticket.application;

import com.itsupport.commandcenter.ticket.domain.TicketStatus;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;

/** A ticket as the application exposes it; {@code allowedTargets} drives the UI's status menu. */
public record TicketView(
        UUID id,
        String easyVistaReference,
        String subject,
        String description,
        String errorMessage,
        String requesterName,
        UUID categoryId,
        UUID subcategoryId,
        String priorityCode,
        TicketStatus status,
        Set<TicketStatus> allowedTargets,
        UUID analystId,
        Instant receivedAt,
        Instant firstResponseAt,
        Instant investigationAt,
        Instant resolvedAt,
        Instant archivedAt,
        TicketStatus statusBeforeArchive,
        Instant createdAt,
        String createdBy,
        Instant updatedAt,
        String updatedBy,
        long version) {
}
