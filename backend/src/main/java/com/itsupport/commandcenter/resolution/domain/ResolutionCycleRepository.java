package com.itsupport.commandcenter.resolution.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

/** Cycles are history: the repository offers no delete. */
public interface ResolutionCycleRepository extends Repository<ResolutionCycle, UUID> {

    ResolutionCycle saveAndFlush(ResolutionCycle cycle);

    void flush();

    boolean existsByTicketId(UUID ticketId);

    /** The cycle being worked on now (at most one, {@code ux_cycles_open}). */
    Optional<ResolutionCycle> findByTicketIdAndClosedAtIsNull(UUID ticketId);

    /** The newest cycle, open or closed. */
    Optional<ResolutionCycle> findFirstByTicketIdOrderByCycleNumberDesc(UUID ticketId);

    List<ResolutionCycle> findAllByTicketIdOrderByCycleNumberAsc(UUID ticketId);
}
