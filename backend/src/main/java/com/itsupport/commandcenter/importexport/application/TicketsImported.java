package com.itsupport.commandcenter.importexport.application;

import java.time.Instant;
import java.util.UUID;

/**
 * Published once per confirmed import, inside the transaction that closes it. Carries counts only,
 * no row data.
 *
 * @param completed {@code false} when the import stopped before the last row
 */
public record TicketsImported(UUID importJobId, UUID actorId, String fileType, boolean completed, long newTickets,
        long reopenedTickets, long changedTickets, long skippedRows, long failedRows, Instant at) {
}
