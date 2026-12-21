package com.itsupport.commandcenter.investigation.application.port;

import java.util.Optional;
import java.util.UUID;

/**
 * Read-only facts the investigation module needs from tables it does not own: the ticket's
 * resolution cycle (written by the resolution module) and the analyst linked to a login account
 * (identity). Implemented by an infrastructure adapter with bound SQL.
 */
public interface InvestigationContextPort {

    /**
     * The ticket's current resolution cycle: the open one, or else the latest; empty when the
     * ticket has no cycle yet.
     */
    Optional<UUID> currentCycleId(UUID ticketId);

    /** The analyst linked to the app user, empty when the account has none. */
    Optional<UUID> analystIdOfUser(UUID appUserId);
}
