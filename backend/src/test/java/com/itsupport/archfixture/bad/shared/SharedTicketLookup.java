package com.itsupport.archfixture.bad.shared;

import com.itsupport.archfixture.bad.ticket.application.TicketQueryService;

/** Architecture fixture (ArchitectureRulesTest), violation: the shared kernel using a module. */
public class SharedTicketLookup {

    TicketQueryService tickets;
}
