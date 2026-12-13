package com.itsupport.archfixture.bad.audit.application;

import com.itsupport.archfixture.bad.ticket.application.TicketQueryService;

/** Architecture fixture (ArchitectureRulesTest), violation: audit calling a service instead of consuming events. */
public class AuditRecorder {

    TicketQueryService tickets;
}
