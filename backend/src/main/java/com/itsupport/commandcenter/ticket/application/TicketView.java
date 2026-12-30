package com.itsupport.commandcenter.ticket.application;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * A ticket as the application exposes it; statuses are {@code TicketStatus} names.
 * {@code allowedTargets} (lifecycle order) drives the UI's status menu and {@code favorite} is for
 * the signed-in user.
 */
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
        String status,
        List<String> allowedTargets,
        UUID analystId,
        Instant receivedAt,
        Instant firstResponseAt,
        Instant investigationAt,
        Instant resolvedAt,
        Instant archivedAt,
        String statusBeforeArchive,
        List<UUID> tagIds,
        boolean favorite,
        Instant createdAt,
        String createdBy,
        Instant updatedAt,
        String updatedBy,
        long version,
        TicketSourceView source,
        String affectedApplication,
        String pastedText) {
}
