package com.itsupport.archfixture.good.audit.application;

import com.itsupport.archfixture.good.ticket.application.TicketStatusChanged;

/** Architecture fixture (ArchitectureRulesTest): audit consumes events only. */
public class TicketAuditListener {

    public String describe(TicketStatusChanged event) {
        return event.ticketId() + ": " + event.from() + " -> " + event.to();
    }
}
