package com.itsupport.archfixture.bad.ticket.domain;

/** Architecture fixture (ArchitectureRulesTest): a repository the api layer must not use. */
public interface TicketRepository {

    Ticket findById(String id);
}
