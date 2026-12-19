package com.itsupport.commandcenter.ticket.domain;

import java.util.List;
import java.util.UUID;
import org.springframework.data.repository.Repository;

/**
 * Read-only access to {@code ticket_status_history}. Rows are written only through the
 * {@link Ticket} aggregate; there is no save, update or delete here.
 */
public interface TicketStatusHistoryRepository extends Repository<TicketStatusHistory, UUID> {

    /** Oldest first; ids are time-ordered, so they break ties between equal instants. */
    List<TicketStatusHistory> findAllByTicketIdOrderByChangedAtAscIdAsc(UUID ticketId);
}
