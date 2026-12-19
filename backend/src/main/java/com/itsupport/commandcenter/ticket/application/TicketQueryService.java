package com.itsupport.commandcenter.ticket.application;

import com.itsupport.commandcenter.shared.error.NotFoundException;
import com.itsupport.commandcenter.ticket.domain.TicketRepository;
import com.itsupport.commandcenter.ticket.domain.TicketStatusHistoryRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Reads of tickets for the API and for other modules (investigation, resolution, sla, ...). */
@Service
@Transactional(readOnly = true)
public class TicketQueryService {

    private final TicketRepository tickets;
    private final TicketStatusHistoryRepository history;

    public TicketQueryService(TicketRepository tickets, TicketStatusHistoryRepository history) {
        this.tickets = tickets;
        this.history = history;
    }

    public TicketView ticket(UUID id) {
        return tickets.findById(id).map(TicketViews::ticket).orElseThrow(() -> NotFoundException.of("Ticket", id));
    }

    /** The registration row first, then one row per transition, oldest first. */
    public List<TicketStatusHistoryView> statusHistory(UUID ticketId) {
        if (!tickets.existsById(ticketId)) {
            throw NotFoundException.of("Ticket", ticketId);
        }
        return history.findAllByTicketIdOrderByChangedAtAscIdAsc(ticketId).stream()
                .map(TicketViews::history)
                .toList();
    }
}
