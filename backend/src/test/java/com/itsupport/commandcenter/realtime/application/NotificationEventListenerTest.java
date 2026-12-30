package com.itsupport.commandcenter.realtime.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.itsupport.commandcenter.importexport.application.TicketsImported;
import com.itsupport.commandcenter.realtime.domain.Notification;
import com.itsupport.commandcenter.realtime.domain.NotificationRepository;
import com.itsupport.commandcenter.realtime.domain.NotificationType;
import com.itsupport.commandcenter.shared.id.UuidGenerator;
import com.itsupport.commandcenter.sla.application.SlaStateChanged;
import com.itsupport.commandcenter.support.MutableClock;
import com.itsupport.commandcenter.ticket.application.TicketCreated;
import com.itsupport.commandcenter.ticket.application.TicketStatusChanged;
import com.itsupport.commandcenter.ticket.domain.TicketStatus;
import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

class NotificationEventListenerTest {

    private static final Instant AT = Instant.parse("2026-12-30T10:00:00Z");
    private static final UUID USER_A = UUID.randomUUID();
    private static final UUID USER_B = UUID.randomUUID();

    private final MutableClock clock = new MutableClock(AT);
    private final UuidGenerator ids = new UuidGenerator(clock);
    private final ServerEventHub hub = new ServerEventHub(clock);
    private final List<Notification> saved = new ArrayList<>();
    private final List<ServerEvent> broadcast = new ArrayList<>();

    private NotificationEventListener listener;

    @BeforeEach
    void setUp() {
        hub.subscribe(new ServerEventSink() {
            @Override
            public void send(ServerEvent event) throws IOException {
                broadcast.add(event);
            }

            @Override
            public void heartbeat() throws IOException {
            }

            @Override
            public void complete() {
            }
        }, AT.plusSeconds(600));

        NotificationRepository repo = stubRepository();
        NotificationUserPort users = () -> List.of(USER_A, USER_B);
        NotificationCommandService commands = new NotificationCommandService(repo, users, ids);
        listener = new NotificationEventListener(commands, hub, ids);
    }

    @Test
    void ticketCreatedNotifiesAllUsersAndBroadcasts() {
        UUID ticketId = UUID.randomUUID();
        listener.on(new TicketCreated(ticketId, "EV-42", "P1", AT.minusSeconds(60), AT));

        assertThat(saved).hasSize(2);
        assertThat(saved).allMatch(n -> n.getType() == NotificationType.TICKET_CREATED);
        assertThat(saved).extracting(Notification::getUserId).containsExactlyInAnyOrder(USER_A, USER_B);
        assertThat(saved.get(0).getTitle()).contains("EV-42");
        assertThat(saved.get(0).getTicketId()).isEqualTo(ticketId);
        assertThat(broadcast).hasSize(1);
        assertThat(broadcast.get(0).type()).isEqualTo(ServerEvent.TYPE_NOTIFICATION);
    }

    @Test
    void ticketReopenedNotifiesAllUsers() {
        UUID ticketId = UUID.randomUUID();
        listener.on(new TicketStatusChanged(ticketId, UUID.randomUUID(), TicketStatus.RESOLVED,
                TicketStatus.REOPENED, "needs more work", AT));

        assertThat(saved).hasSize(2);
        assertThat(saved).allMatch(n -> n.getType() == NotificationType.TICKET_REOPENED);
        assertThat(broadcast).hasSize(1);
    }

    @Test
    void nonReopenedStatusChangeDoesNotNotify() {
        UUID ticketId = UUID.randomUUID();
        listener.on(new TicketStatusChanged(ticketId, UUID.randomUUID(), TicketStatus.NEW,
                TicketStatus.IN_PROGRESS, null, AT));

        assertThat(saved).isEmpty();
        assertThat(broadcast).isEmpty();
    }

    @Test
    void slaApproachingCreatesAtRiskNotification() {
        UUID ticketId = UUID.randomUUID();
        UUID trackingId = UUID.randomUUID();
        UUID cycleId = UUID.randomUUID();
        listener.on(new SlaStateChanged(ticketId, trackingId, cycleId, "WITHIN_SLA", "APPROACHING", AT));

        assertThat(saved).hasSize(2);
        assertThat(saved).allMatch(n -> n.getType() == NotificationType.SLA_AT_RISK);
        assertThat(broadcast).hasSize(1);
    }

    @Test
    void slaCriticalCreatesAtRiskNotification() {
        UUID ticketId = UUID.randomUUID();
        UUID trackingId = UUID.randomUUID();
        UUID cycleId = UUID.randomUUID();
        listener.on(new SlaStateChanged(ticketId, trackingId, cycleId, "APPROACHING", "CRITICAL", AT));

        assertThat(saved).hasSize(2);
        assertThat(saved).allMatch(n -> n.getType() == NotificationType.SLA_AT_RISK);
    }

    @Test
    void slaBreachedCreatesBreachedNotification() {
        UUID ticketId = UUID.randomUUID();
        UUID trackingId = UUID.randomUUID();
        UUID cycleId = UUID.randomUUID();
        listener.on(new SlaStateChanged(ticketId, trackingId, cycleId, "CRITICAL", "BREACHED", AT));

        assertThat(saved).hasSize(2);
        assertThat(saved).allMatch(n -> n.getType() == NotificationType.SLA_BREACHED);
        assertThat(saved.get(0).getTitle()).isEqualTo("SLA breached");
    }

    @Test
    void slaResolvedWithinDoesNotNotify() {
        UUID ticketId = UUID.randomUUID();
        UUID trackingId = UUID.randomUUID();
        UUID cycleId = UUID.randomUUID();
        listener.on(new SlaStateChanged(ticketId, trackingId, cycleId, "WITHIN_SLA", "RESOLVED_WITHIN_SLA", AT));

        assertThat(saved).isEmpty();
        assertThat(broadcast).isEmpty();
    }

    @Test
    void importCreatesOneGroupedNotificationForActor() {
        UUID jobId = UUID.randomUUID();
        listener.on(new TicketsImported(jobId, USER_A, "CSV", true, 5, 2, 1, 0, 0, AT));

        assertThat(saved).hasSize(1);
        Notification n = saved.get(0);
        assertThat(n.getType()).isEqualTo(NotificationType.IMPORT_COMPLETED);
        assertThat(n.getUserId()).isEqualTo(USER_A);
        assertThat(n.getGroupKey()).isEqualTo("import:" + jobId);
        assertThat(n.getTitle()).contains("completed");
        assertThat(n.getBody()).contains("8 tickets imported");
        assertThat(n.getTicketId()).isNull();
    }

    @Test
    void importWithFailuresIncludesFailCountInBody() {
        UUID jobId = UUID.randomUUID();
        listener.on(new TicketsImported(jobId, USER_B, "XLSX", false, 3, 0, 0, 2, 1, AT));

        assertThat(saved).hasSize(1);
        assertThat(saved.get(0).getBody()).contains("1 rows failed");
        assertThat(saved.get(0).getTitle()).contains("partially completed");
    }

    private NotificationRepository stubRepository() {
        return new NotificationRepository() {
            @Override
            public Page<Notification> findByUserIdOrderByCreatedAtDesc(UUID userId, Pageable pageable) {
                return Page.empty();
            }

            @Override
            public long countUnreadByUserId(UUID userId) {
                return 0;
            }

            @Override
            public List<Notification> findByUserIdAndReadFalse(UUID userId) {
                return List.of();
            }

            @Override
            public int markAllReadByUserId(UUID userId) {
                return 0;
            }

            @Override
            public <S extends Notification> S save(S entity) {
                saved.add(entity);
                return entity;
            }

            // Minimal stubs for unused JpaRepository methods
            @Override public <S extends Notification> List<S> saveAll(Iterable<S> entities) { throw new UnsupportedOperationException(); }
            @Override public Optional<Notification> findById(UUID uuid) { return Optional.empty(); }
            @Override public boolean existsById(UUID uuid) { return false; }
            @Override public List<Notification> findAll() { return List.of(); }
            @Override public List<Notification> findAllById(Iterable<UUID> uuids) { return List.of(); }
            @Override public long count() { return 0; }
            @Override public void deleteById(UUID uuid) { }
            @Override public void delete(Notification entity) { }
            @Override public void deleteAllById(Iterable<? extends UUID> uuids) { }
            @Override public void deleteAll(Iterable<? extends Notification> entities) { }
            @Override public void deleteAll() { }
            @Override public void flush() { }
            @Override public <S extends Notification> S saveAndFlush(S entity) { return save(entity); }
            @Override public <S extends Notification> List<S> saveAllAndFlush(Iterable<S> entities) { throw new UnsupportedOperationException(); }
            @Override public void deleteAllInBatch(Iterable<Notification> entities) { }
            @Override public void deleteAllByIdInBatch(Iterable<UUID> uuids) { }
            @Override public void deleteAllInBatch() { }
            @Override public Notification getOne(UUID uuid) { throw new UnsupportedOperationException(); }
            @Override public Notification getById(UUID uuid) { throw new UnsupportedOperationException(); }
            @Override public Notification getReferenceById(UUID uuid) { throw new UnsupportedOperationException(); }
            @Override public <S extends Notification> Optional<S> findOne(org.springframework.data.domain.Example<S> example) { return Optional.empty(); }
            @Override public <S extends Notification> List<S> findAll(org.springframework.data.domain.Example<S> example) { return List.of(); }
            @Override public <S extends Notification> List<S> findAll(org.springframework.data.domain.Example<S> example, org.springframework.data.domain.Sort sort) { return List.of(); }
            @Override public <S extends Notification> Page<S> findAll(org.springframework.data.domain.Example<S> example, Pageable pageable) { return Page.empty(); }
            @Override public <S extends Notification> long count(org.springframework.data.domain.Example<S> example) { return 0; }
            @Override public <S extends Notification> boolean exists(org.springframework.data.domain.Example<S> example) { return false; }
            @Override public <S extends Notification, R> R findBy(org.springframework.data.domain.Example<S> example, java.util.function.Function<org.springframework.data.repository.query.FluentQuery.FetchableFluentQuery<S>, R> queryFunction) { throw new UnsupportedOperationException(); }
            @Override public List<Notification> findAll(org.springframework.data.domain.Sort sort) { return List.of(); }
            @Override public Page<Notification> findAll(Pageable pageable) { return Page.empty(); }
        };
    }
}
