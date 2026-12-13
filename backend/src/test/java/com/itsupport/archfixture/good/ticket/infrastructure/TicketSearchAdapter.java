package com.itsupport.archfixture.good.ticket.infrastructure;

import com.itsupport.archfixture.good.ticket.application.TicketQueryService;
import com.itsupport.archfixture.good.ticket.domain.Ticket;

/** Architecture fixture (ArchitectureRulesTest): infrastructure may use domain and application. */
public class TicketSearchAdapter {

    private final TicketQueryService queries;

    public TicketSearchAdapter(TicketQueryService queries) {
        this.queries = queries;
    }

    public String index(Ticket ticket) {
        return ticket.getReference().value() + "/" + queries.countOpen();
    }
}
