package com.itsupport.commandcenter.resolution.application;

import java.time.Instant;
import java.util.UUID;

/** A ticket was resolved: its cycle closed and the resolution row was recorded (same transaction). */
public record TicketResolved(UUID ticketId, UUID cycleId, int cycleNumber, UUID resolutionId, String slaOutcome,
        Instant at) {
}
