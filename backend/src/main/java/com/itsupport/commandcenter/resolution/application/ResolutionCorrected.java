package com.itsupport.commandcenter.resolution.application;

import java.time.Instant;
import java.util.UUID;

/** A resolution was corrected: {@code resolutionId} is the new row, superseding {@code supersededId}. */
public record ResolutionCorrected(UUID ticketId, UUID cycleId, UUID resolutionId, UUID supersededId, Instant at) {
}
