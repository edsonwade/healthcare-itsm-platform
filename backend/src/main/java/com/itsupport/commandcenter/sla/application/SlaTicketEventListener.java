package com.itsupport.commandcenter.sla.application;

import com.itsupport.commandcenter.sla.application.port.ResolutionCyclePort;
import com.itsupport.commandcenter.ticket.application.TicketCreated;
import com.itsupport.commandcenter.ticket.application.TicketQueryService;
import com.itsupport.commandcenter.ticket.application.TicketStatusChanged;
import java.util.Objects;
import java.util.UUID;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Starts and moves the SLA clock with the ticket lifecycle. Registration and reopening open a
 * resolution cycle (the resolution module's listener runs first); the clock of that cycle starts
 * here, at the instant the cycle opened. Every other transition moves the running clock.
 *
 * <p>Plain (synchronous) listeners: they run inside the transaction of the registration or status
 * change, so the SLA and the status commit or roll back together (APPLICATION_ARCHITECTURE.md §2).
 * Status names are read as text, which keeps the sla module off the ticket domain.
 */
@Component
public class SlaTicketEventListener {

    static final String REOPENED = "REOPENED";
    static final String ARCHIVED = "ARCHIVED";

    private final SlaTrackingCommandService trackings;
    private final ResolutionCyclePort cycles;
    private final TicketQueryService tickets;

    public SlaTicketEventListener(SlaTrackingCommandService trackings, ResolutionCyclePort cycles,
            TicketQueryService tickets) {
        this.trackings = trackings;
        this.cycles = cycles;
        this.tickets = tickets;
    }

    @EventListener
    public void on(TicketCreated event) {
        startOpenCycle(event.ticketId(), event.priorityCode());
    }

    @EventListener
    public void on(TicketStatusChanged event) {
        String from = Objects.toString(event.from(), null);
        String to = Objects.toString(event.to(), null);
        // Unarchiving back to REOPENED restores the ticket: its cycle and clock already exist.
        if (REOPENED.equals(to) && !ARCHIVED.equals(from)) {
            startOpenCycle(event.ticketId(), tickets.ticket(event.ticketId()).priorityCode());
        } else {
            trackings.onStatusChanged(event.ticketId(), from, to, event.at());
        }
    }

    private void startOpenCycle(UUID ticketId, String priorityCode) {
        cycles.openCycle(ticketId)
                .ifPresent(cycle -> trackings.startCycle(ticketId, cycle.id(), priorityCode, cycle.openedAt()));
    }
}
