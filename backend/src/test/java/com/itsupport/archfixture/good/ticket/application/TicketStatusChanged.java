package com.itsupport.archfixture.good.ticket.application;

import java.util.UUID;

/** Architecture fixture (ArchitectureRulesTest): an event other modules may consume. */
public record TicketStatusChanged(UUID ticketId, String from, String to) {
}
