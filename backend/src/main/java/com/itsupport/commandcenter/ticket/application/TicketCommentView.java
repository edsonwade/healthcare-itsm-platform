package com.itsupport.commandcenter.ticket.application;

import java.time.Instant;
import java.util.UUID;

/** A ticket comment; {@code createdBy} is its author. */
public record TicketCommentView(
        UUID id,
        UUID ticketId,
        String body,
        Instant createdAt,
        String createdBy,
        Instant updatedAt,
        String updatedBy,
        long version) {
}
