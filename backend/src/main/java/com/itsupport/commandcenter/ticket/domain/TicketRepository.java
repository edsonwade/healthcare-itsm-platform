package com.itsupport.commandcenter.ticket.domain;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TicketRepository extends JpaRepository<Ticket, UUID> {

    boolean existsByEasyvistaReference(String easyvistaReference);
}
