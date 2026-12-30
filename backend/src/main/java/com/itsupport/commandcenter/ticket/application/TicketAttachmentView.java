package com.itsupport.commandcenter.ticket.application;

import java.time.Instant;
import java.util.UUID;

/** Metadata of a ticket attachment; {@code createdBy} is the uploader. The storage key stays inside. */
public record TicketAttachmentView(
        UUID id,
        UUID ticketId,
        String fileName,
        String contentType,
        long sizeBytes,
        String sha256Checksum,
        Instant createdAt,

        String createdBy,
        String affectedApplication,
        String screenLabel,
        String extractedText) {

        String createdBy) {

}
