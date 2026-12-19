package com.itsupport.commandcenter.ticket.application;

import java.time.Instant;
import java.util.UUID;

/** Published inside the updating transaction when a ticket's editable fields or tags were replaced. */
public record TicketUpdated(UUID ticketId, Instant at) {
}
