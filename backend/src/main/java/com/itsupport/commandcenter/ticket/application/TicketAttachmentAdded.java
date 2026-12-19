package com.itsupport.commandcenter.ticket.application;

import java.time.Instant;
import java.util.UUID;

/** Published inside the uploading transaction when a file was attached to a ticket. */
public record TicketAttachmentAdded(UUID ticketId, UUID attachmentId, Instant at) {
}
