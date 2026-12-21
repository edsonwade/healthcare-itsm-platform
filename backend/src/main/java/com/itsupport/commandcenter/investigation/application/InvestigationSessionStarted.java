package com.itsupport.commandcenter.investigation.application;

import java.time.Instant;
import java.util.UUID;

/** Published inside the starting transaction when a user starts or resumes working on an investigation. */
public record InvestigationSessionStarted(UUID investigationId, UUID sessionId, UUID ticketId, UUID appUserId,
        Instant at) {
}
