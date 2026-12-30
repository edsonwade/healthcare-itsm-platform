package com.itsupport.commandcenter.ticket.api.dto;

import com.itsupport.commandcenter.ticket.application.TicketAttachmentView;
import java.time.Instant;
import java.util.UUID;

/** Metadata of a ticket attachment; {@code createdBy} is the uploader. */
public record AttachmentResponse(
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

    public static AttachmentResponse from(TicketAttachmentView view) {
        return new AttachmentResponse(view.id(), view.ticketId(), view.fileName(), view.contentType(),
                view.sizeBytes(), view.sha256Checksum(), view.createdAt(), view.createdBy(),
                view.affectedApplication(), view.screenLabel(), view.extractedText());

        String createdBy) {

    public static AttachmentResponse from(TicketAttachmentView view) {
        return new AttachmentResponse(view.id(), view.ticketId(), view.fileName(), view.contentType(),
                view.sizeBytes(), view.sha256Checksum(), view.createdAt(), view.createdBy());

    }
}
