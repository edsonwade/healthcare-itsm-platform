package com.itsupport.commandcenter.sla.application.port;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** Read access to the resolution cycles, which the resolution module owns. */
public interface ResolutionCyclePort {

    /** The ticket's open cycle (at most one). */
    Optional<OpenCycle> openCycle(UUID ticketId);

    /** An open cycle and when it opened. */
    record OpenCycle(UUID id, Instant openedAt) {
    }
}
