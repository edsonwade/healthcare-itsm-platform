package com.itsupport.commandcenter.ticket.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TicketAttachmentRepository extends JpaRepository<TicketAttachment, UUID> {

    /** Oldest first; ids are time-ordered, so they break ties. */
    List<TicketAttachment> findAllByTicketIdOrderByCreatedAtAscIdAsc(UUID ticketId);

    Optional<TicketAttachment> findByIdAndTicketId(UUID id, UUID ticketId);
}
