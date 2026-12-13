package com.itsupport.archfixture.good.ticket.api;

import com.itsupport.archfixture.good.ticket.api.dto.TicketResponse;
import com.itsupport.archfixture.good.ticket.application.TicketCommandService;
import java.util.UUID;

/** Architecture fixture (ArchitectureRulesTest): the api layer talks to application only. */
public class TicketController {

    private final TicketCommandService commands;

    public TicketController(TicketCommandService commands) {
        this.commands = commands;
    }

    public TicketResponse register(String reference) {
        return new TicketResponse(commands.register(UUID.randomUUID(), reference));
    }
}
