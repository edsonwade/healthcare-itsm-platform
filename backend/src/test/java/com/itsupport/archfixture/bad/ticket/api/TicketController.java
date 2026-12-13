package com.itsupport.archfixture.bad.ticket.api;

import com.itsupport.archfixture.bad.ticket.domain.TicketRepository;

/** Architecture fixture (ArchitectureRulesTest), violation: controller using a repository. */
public class TicketController {

    TicketRepository repository;
}
