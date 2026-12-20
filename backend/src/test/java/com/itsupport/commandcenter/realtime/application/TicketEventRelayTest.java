package com.itsupport.commandcenter.realtime.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.itsupport.commandcenter.shared.id.UuidGenerator;
import com.itsupport.commandcenter.support.MutableClock;
import com.itsupport.commandcenter.ticket.application.TicketAttachmentAdded;
import com.itsupport.commandcenter.ticket.application.TicketCreated;
import com.itsupport.commandcenter.ticket.application.TicketStatusChanged;
import com.itsupport.commandcenter.ticket.application.TicketUpdated;
import com.itsupport.commandcenter.ticket.domain.TicketStatus;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** TASK-024: which stream message each ticket event becomes (the after-commit timing is in StreamApiIT). */
class TicketEventRelayTest {

    private static final Instant AT = Instant.parse("2026-12-20T10:00:00Z");

    private final MutableClock clock = new MutableClock(AT);
    private final ServerEventHub hub = new ServerEventHub(clock);
    private final TicketEventRelay relay = new TicketEventRelay(hub, new UuidGenerator(clock));
    private final List<ServerEvent> sent = new ArrayList<>();
    private final UUID ticketId = UUID.randomUUID();

    @BeforeEach
    void openStream() {
        hub.subscribe(new ServerEventSink() {
            @Override
            public void send(ServerEvent event) {
                sent.add(event);
            }

            @Override
            public void heartbeat() {
            }

            @Override
            public void complete() {
            }
        }, AT.plusSeconds(600));
    }

    @Test
    void shouldRelayARegistrationAsTicketCreated() {
        relay.on(new TicketCreated(ticketId, "EV-1", "P2", AT.minusSeconds(60), AT));

        ServerEvent event = sent.get(0);
        assertThat(event.type()).isEqualTo("ticket.created");
        assertThat(event.ticketId()).isEqualTo(ticketId);
        assertThat(event.occurredAt()).isEqualTo(AT);
        assertThat(event.payload()).containsEntry("easyVistaReference", "EV-1").containsEntry("priorityCode", "P2");
    }

    @Test
    void shouldRelayATransitionWithoutItsFreeTextReason() {
        UUID historyId = UUID.randomUUID();

        relay.on(new TicketStatusChanged(ticketId, historyId, TicketStatus.NEW, TicketStatus.IN_PROGRESS,
                "private note", AT));

        ServerEvent event = sent.get(0);
        assertThat(event.type()).isEqualTo("ticket.status-changed");
        assertThat(event.payload()).containsEntry("from", "NEW").containsEntry("to", "IN_PROGRESS")
                .containsEntry("historyId", historyId).doesNotContainValue("private note");
    }

    @Test
    void shouldRelayEditsAndAttachmentsAsTicketUpdated() {
        UUID attachmentId = UUID.randomUUID();

        relay.on(new TicketUpdated(ticketId, AT));
        relay.on(new TicketAttachmentAdded(ticketId, attachmentId, AT));

        assertThat(sent).extracting(ServerEvent::type).containsExactly("ticket.updated", "ticket.updated");
        assertThat(sent.get(0).payload()).containsEntry("change", "fields");
        assertThat(sent.get(1).payload()).containsEntry("change", "attachment-added")
                .containsEntry("attachmentId", attachmentId);
        assertThat(sent.get(0).id()).isNotEqualTo(sent.get(1).id());
    }
}
