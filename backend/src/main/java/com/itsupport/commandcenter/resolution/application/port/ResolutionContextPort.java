package com.itsupport.commandcenter.resolution.application.port;

import java.util.Optional;
import java.util.UUID;

/**
 * Read-only facts the resolution module needs from tables other modules own: the SLA result of a
 * cycle ({@code sla_tracking}, written by the sla module) and the analyst of an app user
 * ({@code analysts}). The module dependency rules let {@code resolution} call only {@code ticket}
 * (ArchitectureRules), so these are plain reads, never calls into those modules.
 */
public interface ResolutionContextPort {

    /** The cycle's SLA clock as stored now; empty when the cycle has no tracking row. */
    Optional<CycleSla> slaOfCycle(UUID cycleId);

    Optional<UUID> analystIdOfUser(UUID appUserId);

    /**
     * @param state           the SLA state name ({@code sla_tracking.sla_state})
     * @param consumedSeconds seconds the SLA clock consumed
     * @param configured      a policy applied ({@code policy_id} not null)
     */
    record CycleSla(String state, long consumedSeconds, boolean configured) {
    }
}
