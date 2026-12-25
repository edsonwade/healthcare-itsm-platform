package com.itsupport.commandcenter.resolution.application;

import java.time.Instant;
import java.util.UUID;

/** A ticket was reopened: its next resolution cycle opened (same transaction). */
public record TicketReopened(UUID ticketId, UUID cycleId, int cycleNumber, String reason, Instant at) {
}
