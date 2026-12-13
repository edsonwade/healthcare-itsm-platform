package com.itsupport.archfixture.bad.identity.application;

import com.itsupport.archfixture.bad.ticket.application.TicketQueryService;

/** Architecture fixture (ArchitectureRulesTest), violations: identity may not use ticket, and this closes a cycle. */
public class AnalystDirectory {

    TicketQueryService tickets;
}
