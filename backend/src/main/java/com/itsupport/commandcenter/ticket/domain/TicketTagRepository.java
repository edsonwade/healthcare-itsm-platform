package com.itsupport.commandcenter.ticket.domain;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TicketTagRepository extends JpaRepository<TicketTag, TicketTag.Key> {

    List<TicketTag> findAllByIdTicketId(UUID ticketId);

    List<TicketTag> findAllByIdTicketIdIn(Collection<UUID> ticketIds);
}
