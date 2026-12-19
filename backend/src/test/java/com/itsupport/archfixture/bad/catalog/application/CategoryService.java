package com.itsupport.archfixture.bad.catalog.application;

import com.itsupport.archfixture.bad.ticket.application.TicketQueryService;

/** Architecture fixture (ArchitectureRulesTest), violation: catalog may not use ticket. */
public class CategoryService {

    TicketQueryService tickets;
}
