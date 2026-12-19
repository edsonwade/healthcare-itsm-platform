package com.itsupport.commandcenter.ticket.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TicketCommentRepository extends JpaRepository<TicketComment, UUID> {

    /** Oldest first; ids are time-ordered, so they break ties. */
    List<TicketComment> findAllByTicketIdOrderByCreatedAtAscIdAsc(UUID ticketId);

    Optional<TicketComment> findByIdAndTicketId(UUID id, UUID ticketId);
}
