package com.itsupport.archfixture.good.sla.application;

import com.itsupport.archfixture.good.ticket.application.TicketQueryService;

/**
 * Architecture fixture (ArchitectureRulesTest): sla uses ticket, and ticket reads sla through this
 * query service, the one cycle APPLICATION_ARCHITECTURE.md §2 documents.
 */
public class SlaQueryService {

    private final TicketQueryService tickets;

    public SlaQueryService(TicketQueryService tickets) {
        this.tickets = tickets;
    }

    public boolean isConfigured() {
        return tickets.countOpen() >= 0;
    }
}
