package com.itsupport.commandcenter.ticket.domain;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface TicketRepository extends JpaRepository<Ticket, UUID>, JpaSpecificationExecutor<Ticket> {

    boolean existsByEasyvistaReference(String easyvistaReference);

    boolean existsByEasyvistaReferenceAndIdNot(String easyvistaReference, UUID excludedId);
}
