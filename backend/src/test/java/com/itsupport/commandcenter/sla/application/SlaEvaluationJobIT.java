package com.itsupport.commandcenter.sla.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.itsupport.commandcenter.sla.application.command.PublishSlaPolicyCommand;
import com.itsupport.commandcenter.support.MutableClock;
import com.itsupport.commandcenter.support.PostgresTestDatabase;
import com.itsupport.commandcenter.ticket.application.TicketCommandService;
import com.itsupport.commandcenter.ticket.application.TicketView;
import com.itsupport.commandcenter.ticket.application.command.ChangeTicketStatusCommand;
import com.itsupport.commandcenter.ticket.application.command.RegisterTicketCommand;
import com.itsupport.commandcenter.ticket.domain.TicketStatus;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;

/**
 * TASK-027: the scheduler pass with a fixed clock on the real schema. {@link SlaStateChanged} is
 * published exactly once per actual state change, never for a pass that keeps the state, and the
 * scheduler trigger itself is not started under the test profile.
 */
@SpringBootTest
@ActiveProfiles("test")
@RecordApplicationEvents
class SlaEvaluationJobIT {

    private static final Instant NOW = Instant.parse("2026-12-21T10:00:00Z");
    private static final String PRIORITY = "P4";

    @TestConfiguration
    static class TestClockConfig {
        @Bean
        @Primary
        MutableClock testClock() {
            return new MutableClock(NOW);
        }
    }

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        PostgresTestDatabase.registerDataSource(registry);
    }

    @Autowired
    private SlaEvaluationJob job;
    @Autowired
    private SlaPolicyCommandService policies;
    @Autowired
    private SlaTrackingCommandService trackings;
    @Autowired
    private TicketCommandService tickets;
    @Autowired
    private MutableClock clock;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private ApplicationEvents events;
    @Autowired
    private org.springframework.context.ApplicationContext context;

    private final List<UUID> ticketIds = new ArrayList<>();
    private final List<UUID> policyIds = new ArrayList<>();

    @BeforeEach
    void signIn() {
        clock.set(NOW);
        Jwt jwt = Jwt.withTokenValue("test-token").header("alg", "ES256").subject("owner-job").build();
        SecurityContextHolder.getContext().setAuthentication(
                new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority("ROLE_OWNER"))));
    }

    @AfterEach
    void cleanUp() {
        SecurityContextHolder.clearContext();
        for (UUID id : ticketIds) {
            jdbc.update("DELETE FROM sla_tracking WHERE ticket_id = ?", id);
            jdbc.update("DELETE FROM ticket_time_entries WHERE ticket_id = ?", id);
            jdbc.update("DELETE FROM ticket_resolution_cycles WHERE ticket_id = ?", id);
            jdbc.update("DELETE FROM ticket_status_history WHERE ticket_id = ?", id);
            jdbc.update("DELETE FROM tickets WHERE id = ?", id);
        }
        for (UUID id : policyIds) {
            jdbc.update("DELETE FROM sla_policies WHERE id = ?", id);
        }
    }

    @Test
    void shouldPublishAnEventOnlyWhenTheStateChanges() {
        SlaPolicyView policy = policies.publish(new PublishSlaPolicyCommand(PRIORITY, null, "CALENDAR", null, 1000, true,
                75, 90, List.of()));
        policyIds.add(policy.id());
        TicketView ticket = tickets.register(RegisterTicketCommand.quick("EV-JOB-" + UUID.randomUUID().toString()
                .substring(0, 8), "Scheduler", PRIORITY, NOW.minusSeconds(60)));
        ticketIds.add(ticket.id());
        UUID cycle = cycle(ticket.id(), NOW);
        SlaTrackingView started = trackings.startCycle(ticket.id(), cycle, PRIORITY, NOW);
        assertThat(started.state()).isEqualTo("WITHIN_SLA");
        assertThat(changesOf(started.id())).isEmpty();

        job.runOnce();
        clock.advance(Duration.ofSeconds(749));
        job.runOnce();
        assertThat(changesOf(started.id())).isEmpty();
        assertThat(row(cycle).get("consumed_seconds")).isEqualTo(749L);

        clock.advance(Duration.ofSeconds(1));
        job.runOnce();
        job.runOnce();
        assertThat(changesOf(started.id())).extracting(SlaStateChanged::from, SlaStateChanged::to)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("WITHIN_SLA", "APPROACHING"));
        assertThat(changesOf(started.id()).get(0).at()).isEqualTo(NOW.plusSeconds(750));
        assertThat(changesOf(started.id()).get(0).ticketId()).isEqualTo(ticket.id());
        assertThat(changesOf(started.id()).get(0).cycleId()).isEqualTo(cycle);

        clock.set(NOW.plusSeconds(1001));
        job.runOnce();
        assertThat(changesOf(started.id())).extracting(SlaStateChanged::to).containsExactly("APPROACHING", "BREACHED");
        assertThat(((Timestamp) row(cycle).get("breached_at")).toInstant()).isEqualTo(NOW.plusSeconds(1000));
        assertThat(row(cycle).get("sla_state")).isEqualTo("BREACHED");

        // Waiting freezes the state: no event. Resolving changes it: one event.
        ticket = tickets.changeStatus(new ChangeTicketStatusCommand(ticket.id(), ticket.version(), TicketStatus.WAITING,
                "customer", null));
        clock.advance(Duration.ofSeconds(500));
        job.runOnce();
        assertThat(changesOf(started.id())).hasSize(2);
        tickets.changeStatus(new ChangeTicketStatusCommand(ticket.id(), ticket.version(), TicketStatus.RESOLVED,
                "done", null));
        assertThat(changesOf(started.id())).extracting(SlaStateChanged::to)
                .containsExactly("APPROACHING", "BREACHED", "RESOLVED_OUTSIDE_SLA");

        // A resolved cycle is no longer evaluated.
        clock.advance(Duration.ofHours(1));
        job.runOnce();
        assertThat(changesOf(started.id())).hasSize(3);
        assertThat(row(cycle).get("waiting_seconds")).isEqualTo(500L);
    }

    @Test
    void shouldNotStartTheBackgroundSchedulerUnderTheTestProfile() {
        assertThat(context.getBeanNamesForType(
                com.itsupport.commandcenter.sla.infrastructure.SlaEvaluationScheduler.class)).isEmpty();
    }

    private List<SlaStateChanged> changesOf(UUID trackingId) {
        return events.stream(SlaStateChanged.class).filter(e -> e.trackingId().equals(trackingId)).toList();
    }

    private UUID cycle(UUID ticketId, Instant openedAt) {
        UUID id = UUID.randomUUID();
        Timestamp at = Timestamp.from(openedAt);
        jdbc.update("INSERT INTO ticket_resolution_cycles (id, ticket_id, cycle_number, opened_at, created_at,"
                + " created_by, updated_at, updated_by, version) VALUES (?, ?, 1, ?, ?, 'test', ?, 'test', 0)",
                id, ticketId, at, at, at);
        return id;
    }

    private Map<String, Object> row(UUID cycleId) {
        return jdbc.queryForMap("SELECT * FROM sla_tracking WHERE cycle_id = ?", cycleId);
    }
}
