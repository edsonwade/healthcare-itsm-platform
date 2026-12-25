package com.itsupport.commandcenter.ticket.domain;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface TicketRepository extends JpaRepository<Ticket, UUID>, JpaSpecificationExecutor<Ticket> {

    boolean existsByEasyvistaReference(String easyvistaReference);

    boolean existsByEasyvistaReferenceAndIdNot(String easyvistaReference, UUID excludedId);

    /** At most 1000 references: Oracle's limit for one IN list. */
    List<Ticket> findAllByEasyvistaReferenceIn(Collection<String> easyvistaReferences);
}
