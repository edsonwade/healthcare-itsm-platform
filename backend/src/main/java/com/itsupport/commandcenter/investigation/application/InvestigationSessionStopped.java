package com.itsupport.commandcenter.investigation.application;

import java.time.Instant;
import java.util.UUID;

/**
 * Published inside the ending transaction when a working interval ends; {@code endKind} is
 * {@code PAUSED} or {@code STOPPED}.
 */
public record InvestigationSessionStopped(UUID investigationId, UUID sessionId, UUID ticketId, UUID appUserId,
        String endKind, Instant startedAt, Instant stoppedAt, long workedSeconds) {
}
