package com.itsupport.commandcenter.realtime.application;

import com.itsupport.commandcenter.shared.id.UuidGenerator;
import com.itsupport.commandcenter.ticket.application.TicketAttachmentAdded;
import com.itsupport.commandcenter.ticket.application.TicketCreated;
import com.itsupport.commandcenter.ticket.application.TicketStatusChanged;
import com.itsupport.commandcenter.ticket.application.TicketUpdated;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Turns ticket events into stream messages (APPLICATION_ARCHITECTURE.md §2: realtime consumes events
 * only).
 *
 * <p>Every handler runs {@code AFTER_COMMIT} and without fallback execution: an event published in a
 * transaction that rolls back, or outside any transaction, never reaches a browser, so a client is
 * never told about a change it cannot read back. A failing broadcast is logged and does not change
 * the answer the user already got.
 */
@Component
public class TicketEventRelay {

    private static final Logger LOG = LoggerFactory.getLogger(TicketEventRelay.class);

    private final ServerEventHub hub;
    private final UuidGenerator ids;

    public TicketEventRelay(ServerEventHub hub, UuidGenerator ids) {
        this.hub = hub;
        this.ids = ids;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void on(TicketCreated event) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("easyVistaReference", event.easyVistaReference());
        payload.put("priorityCode", event.priorityCode());
        relay(new ServerEvent(ids.next(), ServerEvent.TYPE_TICKET_CREATED, event.ticketId(), payload, event.at()));
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void on(TicketUpdated event) {
        relay(new ServerEvent(ids.next(), ServerEvent.TYPE_TICKET_UPDATED, event.ticketId(),
                Map.of("change", "fields"), event.at()));
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void on(TicketAttachmentAdded event) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("change", "attachment-added");
        payload.put("attachmentId", event.attachmentId());
        relay(new ServerEvent(ids.next(), ServerEvent.TYPE_TICKET_UPDATED, event.ticketId(), payload, event.at()));
    }

    /** The free-text reason stays out of the stream; clients read it from the status history. */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void on(TicketStatusChanged event) {
        Map<String, Object> payload = new LinkedHashMap<>();
        // Objects.toString: the enum's own name, without depending on ticket.domain (events only).
        payload.put("from", Objects.toString(event.from(), null));
        payload.put("to", Objects.toString(event.to(), null));
        payload.put("historyId", event.historyId());
        relay(new ServerEvent(ids.next(), ServerEvent.TYPE_TICKET_STATUS_CHANGED, event.ticketId(), payload,
                event.at()));
    }

    private void relay(ServerEvent event) {
        try {
            hub.broadcast(event);
        } catch (RuntimeException failed) {
            LOG.error("Stream event {} for ticket {} could not be sent", event.type(), event.ticketId(), failed);
        }
    }
}
