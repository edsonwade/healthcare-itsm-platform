package com.itsupport.commandcenter.investigation.application;

import com.itsupport.commandcenter.ticket.application.TicketCreated;
import com.itsupport.commandcenter.ticket.application.TicketStatusChanged;
import java.util.Objects;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Records the time per Kanban stage on every ticket transition. A plain (synchronous) listener: it
 * runs inside the transaction of the registration or status change, so the stage intervals and the
 * status commit or roll back together (APPLICATION_ARCHITECTURE.md §2). Status names are read as
 * text, which keeps the investigation module off the ticket domain.
 */
@Component
public class TicketStageEventListener {

    /** Registration puts a ticket in NEW (APPLICATION_ARCHITECTURE.md §3). */
    static final String REGISTERED_STATUS = "NEW";

    private final TimeEntryCommandService timeEntries;

    public TicketStageEventListener(TimeEntryCommandService timeEntries) {
        this.timeEntries = timeEntries;
    }

    @EventListener
    public void on(TicketCreated event) {
        timeEntries.onRegistered(event.ticketId(), REGISTERED_STATUS, event.at());
    }

    @EventListener
    public void on(TicketStatusChanged event) {
        timeEntries.onStatusChanged(event.ticketId(), Objects.toString(event.to(), null), event.at());
    }
}
