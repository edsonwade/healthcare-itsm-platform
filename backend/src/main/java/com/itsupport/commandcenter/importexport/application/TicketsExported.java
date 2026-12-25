package com.itsupport.commandcenter.importexport.application;

import java.time.Instant;
import java.util.UUID;

/**
 * Published once per export, before the file is handed over. Carries the count only, no ticket data
 * and no search text.
 *
 * @param filtered {@code false} when every ticket that is not archived was asked for
 */
public record TicketsExported(UUID actorId, String fileType, long tickets, boolean filtered, Instant at) {
}
