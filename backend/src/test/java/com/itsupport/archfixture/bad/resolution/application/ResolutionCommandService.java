package com.itsupport.archfixture.bad.resolution.application;

import com.itsupport.archfixture.bad.ticket.domain.Ticket;

/** Architecture fixture (ArchitectureRulesTest), violation: resolution touching ticket's entity, not its application API. */
public class ResolutionCommandService {

    Ticket ticket;
}
