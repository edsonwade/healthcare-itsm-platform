package com.itsupport.archfixture.good.ticket.application;

import com.itsupport.archfixture.good.sla.application.SlaQueryService;
import com.itsupport.archfixture.good.ticket.domain.Ticket;
import com.itsupport.archfixture.good.ticket.domain.TicketRepository;
import java.util.UUID;

/** Architecture fixture (ArchitectureRulesTest): uses its own domain and reads sla through SlaQueryService. */
public class TicketCommandService {

    private final TicketRepository tickets;
    private final SlaQueryService slaQueries;

    public TicketCommandService(TicketRepository tickets, SlaQueryService slaQueries) {
        this.tickets = tickets;
        this.slaQueries = slaQueries;
    }

    public UUID register(UUID id, String reference) {
        slaQueries.isConfigured();
        return tickets.save(new Ticket(id, reference)).getId();
    }
}
