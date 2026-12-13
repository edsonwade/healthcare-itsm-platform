package com.itsupport.archfixture.good.ticket.domain;

import java.util.UUID;
import org.springframework.data.repository.Repository;

/** Architecture fixture (ArchitectureRulesTest): Spring Data repositories are allowed in domain (ADR-002). */
public interface TicketRepository extends Repository<Ticket, UUID> {

    Ticket save(Ticket ticket);
}
