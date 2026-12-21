package com.itsupport.commandcenter.investigation.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

/** Time entries are history: the repository offers no delete. */
public interface TicketTimeEntryRepository extends Repository<TicketTimeEntry, UUID> {

    TicketTimeEntry saveAndFlush(TicketTimeEntry entry);

    void flush();

    /** The stage the ticket is in now. */
    Optional<TicketTimeEntry> findByTicketIdAndExitedAtIsNull(UUID ticketId);

    /** Oldest first; ids are time-ordered, so they break ties between equal instants. */
    List<TicketTimeEntry> findAllByTicketIdOrderByEnteredAtAscIdAsc(UUID ticketId);
}
