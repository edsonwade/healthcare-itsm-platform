package com.itsupport.commandcenter.investigation.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

/** Investigations are never deleted: the repository offers no delete. */
public interface InvestigationRepository extends Repository<Investigation, UUID> {

    Investigation saveAndFlush(Investigation investigation);

    void flush();

    Optional<Investigation> findById(UUID id);

    /** Oldest first; ids are time-ordered, so they break ties between equal instants. */
    List<Investigation> findAllByTicketIdOrderByCreatedAtAscIdAsc(UUID ticketId);
}
