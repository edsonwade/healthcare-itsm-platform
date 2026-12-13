package com.itsupport.archfixture.bad.ticket.application;

import com.itsupport.archfixture.bad.ticket.api.TicketController;

/** Architecture fixture (ArchitectureRulesTest), violation: application calling the api layer. */
public class TicketCommandService {

    TicketController controller;
}
