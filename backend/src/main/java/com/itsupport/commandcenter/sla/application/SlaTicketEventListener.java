package com.itsupport.commandcenter.sla.application;

import com.itsupport.commandcenter.ticket.application.TicketStatusChanged;
import java.util.Objects;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Moves the SLA clock with the ticket lifecycle. A plain (synchronous) listener: it runs inside the
 * transaction of the status change, so the SLA and the status commit or roll back together
 * (APPLICATION_ARCHITECTURE.md §2). Status names are read as text, which keeps the sla module off
 * the ticket domain.
 */
@Component
public class SlaTicketEventListener {

    private final SlaTrackingCommandService trackings;

    public SlaTicketEventListener(SlaTrackingCommandService trackings) {
        this.trackings = trackings;
    }

    @EventListener
    public void on(TicketStatusChanged event) {
        trackings.onStatusChanged(event.ticketId(), Objects.toString(event.from(), null),
                Objects.toString(event.to(), null), event.at());
    }
}
