package com.itsupport.commandcenter.ticket.application;

import java.time.Instant;
import java.util.UUID;

/** Published inside the registering transaction; side reactions listen AFTER_COMMIT. */
public record TicketCreated(UUID ticketId, String easyVistaReference, String priorityCode, Instant receivedAt,
        Instant at) {
}
