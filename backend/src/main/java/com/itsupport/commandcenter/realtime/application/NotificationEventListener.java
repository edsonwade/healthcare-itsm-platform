package com.itsupport.commandcenter.realtime.application;

import com.itsupport.commandcenter.importexport.application.TicketsImported;
import com.itsupport.commandcenter.realtime.domain.NotificationType;
import com.itsupport.commandcenter.shared.id.UuidGenerator;
import com.itsupport.commandcenter.sla.application.SlaStateChanged;
import com.itsupport.commandcenter.ticket.application.TicketCreated;
import com.itsupport.commandcenter.ticket.application.TicketStatusChanged;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Creates stored notifications from domain events (TASK-052). Every handler runs AFTER_COMMIT so a
 * notification is never stored for a change that rolled back (AC-1). After storing, a
 * {@code notification} SSE event is broadcast so connected browsers can update their unread count.
 */
@Component
public class NotificationEventListener {

    static final String REOPENED = "REOPENED";
    static final String APPROACHING = "APPROACHING";
    static final String CRITICAL = "CRITICAL";
    static final String BREACHED = "BREACHED";

    private static final Logger LOG = LoggerFactory.getLogger(NotificationEventListener.class);

    private final NotificationCommandService commands;
    private final ServerEventHub hub;
    private final UuidGenerator ids;

    public NotificationEventListener(NotificationCommandService commands, ServerEventHub hub, UuidGenerator ids) {
        this.commands = commands;
        this.hub = hub;
        this.ids = ids;
    }

    private void broadcastNotification(String notificationType, UUID ticketId, Instant at) {
        try {
            hub.broadcast(new ServerEvent(ids.next(), ServerEvent.TYPE_NOTIFICATION, ticketId,
                    Map.of("notificationType", notificationType), at));
        } catch (RuntimeException failed) {
            LOG.error("SSE broadcast for notification {} failed", notificationType, failed);
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void on(TicketCreated event) {
        try {
            String ref = event.easyVistaReference() != null ? event.easyVistaReference() : "new ticket";
            commands.notifyAllUsers(NotificationType.TICKET_CREATED, event.ticketId(),
                    "Ticket created: " + ref,
                    "A new " + event.priorityCode() + " ticket has been registered.",
                    event.at());
            broadcastNotification("TICKET_CREATED", event.ticketId(), event.at());
        } catch (RuntimeException failed) {
            LOG.error("Notification for ticket.created {} failed", event.ticketId(), failed);
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void on(TicketStatusChanged event) {
        if (!REOPENED.equals(event.to() != null ? String.valueOf(event.to()) : null)) {
            return;
        }
        try {
            commands.notifyAllUsers(NotificationType.TICKET_REOPENED, event.ticketId(),
                    "Ticket reopened",
                    event.reason() != null ? "Reason: " + event.reason() : null,
                    event.at());
            broadcastNotification("TICKET_REOPENED", event.ticketId(), event.at());
        } catch (RuntimeException failed) {
            LOG.error("Notification for ticket.reopened {} failed", event.ticketId(), failed);
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void on(SlaStateChanged event) {
        NotificationType type;
        String title;
        if (APPROACHING.equals(event.to()) || CRITICAL.equals(event.to())) {
            type = NotificationType.SLA_AT_RISK;
            title = "SLA at risk";
        } else if (BREACHED.equals(event.to())) {
            type = NotificationType.SLA_BREACHED;
            title = "SLA breached";
        } else {
            return;
        }
        try {
            commands.notifyAllUsers(type, event.ticketId(), title,
                    "SLA state changed from " + event.from() + " to " + event.to() + ".",
                    event.at());
            broadcastNotification(type.name(), event.ticketId(), event.at());
        } catch (RuntimeException failed) {
            LOG.error("Notification for sla.state-changed {} failed", event.ticketId(), failed);
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void on(TicketsImported event) {
        try {
            String groupKey = "import:" + event.importJobId();
            long total = event.newTickets() + event.reopenedTickets() + event.changedTickets();
            String title = "Import " + (event.completed() ? "completed" : "partially completed");
            String body = total + " tickets imported (" + event.newTickets() + " new, "
                    + event.reopenedTickets() + " reopened, " + event.changedTickets() + " changed).";
            if (event.failedRows() > 0) {
                body += " " + event.failedRows() + " rows failed.";
            }
            commands.notifyUser(event.actorId(), NotificationType.IMPORT_COMPLETED, null, title, body,
                    groupKey, event.at());
            broadcastNotification("IMPORT_COMPLETED", null, event.at());
        } catch (RuntimeException failed) {
            LOG.error("Notification for import {} failed", event.importJobId(), failed);
        }
    }
}
