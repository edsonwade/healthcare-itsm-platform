package com.itsupport.archfixture.bad.ticket.domain;

import org.springframework.http.HttpStatus;

/** Architecture fixture (ArchitectureRulesTest), violation: Spring Web type in the domain. */
public class TicketWithHttpStatus {

    HttpStatus status;
}
