package com.itsupport.commandcenter.sla.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.itsupport.commandcenter.shared.error.ConflictException;
import com.itsupport.commandcenter.shared.error.DomainRuleViolationException;
import com.itsupport.commandcenter.shared.error.NotFoundException;
import com.itsupport.commandcenter.sla.application.command.PublishSlaPolicyCommand;
import com.itsupport.commandcenter.support.PostgresTestDatabase;
import com.itsupport.commandcenter.ticket.application.TicketCommandService;
import com.itsupport.commandcenter.ticket.application.TicketView;
import com.itsupport.commandcenter.ticket.application.command.ChangeTicketStatusCommand;
import com.itsupport.commandcenter.ticket.application.command.RegisterTicketCommand;
import com.itsupport.commandcenter.ticket.domain.TicketStatus;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * TASK-026: SLA policies and tracking through the application services on the real schema
 * (PostgreSQL Testcontainer, ddl-auto=validate): policy versioning, NOT_CONFIGURED, one tracking row
 * per cycle, and the clock moved by real ticket status changes (synchronous listener).
 */
@SpringBootTest
@ActiveProfiles("test")
class SlaTrackingIT {

    private static final String CONFIGURED = "P3";
    private static final String UNCONFIGURED = "P5";

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        PostgresTestDatabase.registerDataSource(registry);
    }

    @Autowired
    private SlaPolicyCommandService policies;
    @Autowired
    private SlaTrackingCommandService trackings;
    @Autowired
    private TicketCommandService tickets;
    @Autowired
    private JdbcTemplate jdbc;

    private final List<UUID> ticketIds = new ArrayList<>();
    private final List<UUID> policyIds = new ArrayList<>();
    private String suffix;

    @BeforeEach
    void signIn() {
        suffix = UUID.randomUUID().toString().substring(0, 8);
        signInAs("OWNER");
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

    // ---------------------------------------------------------------- AC-4: policy versioning

    @Test
    void shouldPublishANewVersionAndRetireThePreviousOne() {
        SlaPolicyView first = publish(3600, true, List.of(50, 100));
        SlaPolicyView second = publish(7200, false, List.of());

        assertThat(first.active()).isTrue();
        assertThat(second.active()).isTrue();
        Map<String, Object> firstRow = policyRow(first.id());
        Map<String, Object> secondRow = policyRow(second.id());
        assertThat(firstRow.get("is_active")).isEqualTo(false);
        assertThat(firstRow.get("target_resolution_seconds")).isEqualTo(3600L);
        assertThat(firstRow.get("escalation_thresholds")).isEqualTo("50,100");
        assertThat(firstRow.get("waiting_pauses_clock")).isEqualTo(true);
        assertThat(secondRow.get("is_active")).isEqualTo(true);
        assertThat(secondRow.get("target_resolution_seconds")).isEqualTo(7200L);
        assertThat(secondRow.get("escalation_thresholds")).isNull();
        assertThat(secondRow.get("timing_mode")).isEqualTo("CALENDAR");
        assertThat(secondRow.get("created_by")).isEqualTo("user-" + suffix);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sla_policies p JOIN ticket_priorities t ON t.id = "
                + "p.priority_id WHERE t.code = ? AND p.is_active AND p.calendar_id IS NULL", Long.class, CONFIGURED))
                .isEqualTo(1L);

        policies.deactivate(second.id());
        assertThat(policyRow(second.id()).get("is_active")).isEqualTo(false);
    }

    @Test
    void shouldLetTheSchemaRefuseTwoActiveVersionsForOnePriorityAndCalendar() {
        SlaPolicyView active = publish(3600, true, List.of());
        UUID duplicate = UUID.randomUUID();
        Timestamp now = Timestamp.from(Instant.now());

        assertThatThrownBy(() -> jdbc.update("INSERT INTO sla_policies (id, priority_id, timing_mode,"
                + " target_resolution_seconds, waiting_pauses_clock, warning_pct, critical_pct, effective_from,"
                + " is_active, created_at, created_by, updated_at, updated_by, version)"
                + " VALUES (?, ?, 'CALENDAR', 60, false, 50, 90, ?, true, ?, 'test', ?, 'test', 0)",
                duplicate, active.priorityId(), now, now, now))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void shouldRejectInvalidTermsUnknownReferencesAndNonOwners() {
        assertThatThrownBy(() -> policies.publish(new PublishSlaPolicyCommand(CONFIGURED, null, "BUSINESS", null, 60,
                true, 50, 90, List.of()))).isInstanceOf(DomainRuleViolationException.class)
                .hasMessageContaining("business calendar");
        assertThatThrownBy(() -> policies.publish(new PublishSlaPolicyCommand(CONFIGURED, null, "WEEKLY", null, 60,
                true, 50, 90, List.of()))).isInstanceOf(DomainRuleViolationException.class);
        assertThatThrownBy(() -> policies.publish(new PublishSlaPolicyCommand(CONFIGURED, null, "CALENDAR", null, 60,
                true, 90, 50, List.of()))).isInstanceOf(DomainRuleViolationException.class);
        assertThatThrownBy(() -> policies.publish(new PublishSlaPolicyCommand(CONFIGURED, UUID.randomUUID(),
                "BUSINESS", null, 60, true, 50, 90, List.of()))).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> policies.publish(new PublishSlaPolicyCommand("P9", null, "CALENDAR", null, 60,
                true, 50, 90, List.of()))).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> policies.deactivate(UUID.randomUUID())).isInstanceOf(NotFoundException.class);

        signInAs("ANALYST");
        assertThatThrownBy(() -> policies.publish(new PublishSlaPolicyCommand(CONFIGURED, null, "CALENDAR", null, 60,
                true, 50, 90, List.of()))).isInstanceOf(AccessDeniedException.class);
    }

    // ---------------------------------------------------------------- AC-1: NOT_CONFIGURED

    @Test
    void shouldTrackACycleWithoutAPolicyAsNotConfigured() {
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sla_policies p JOIN ticket_priorities t ON t.id = "
                + "p.priority_id WHERE t.code = ? AND p.is_active", Long.class, UNCONFIGURED)).isZero();
        TicketView ticket = register(UNCONFIGURED);
        Instant start = now();
        UUID cycle = cycle(ticket.id(), start);

        SlaTrackingView view = trackings.startCycle(ticket.id(), cycle, UNCONFIGURED, start);

        assertThat(view.state()).isEqualTo("NOT_CONFIGURED");
        assertThat(view.policyId()).isNull();
        assertThat(view.deadlineAt()).isNull();
        assertThat(view.timingMode()).isNull();
        Map<String, Object> row = trackingRow(cycle);
        assertThat(row.get("sla_state")).isEqualTo("NOT_CONFIGURED");
        assertThat(row.get("policy_id")).isNull();
        assertThat(row.get("deadline_at")).isNull();

        UUID otherCycle = UUID.randomUUID();
        TicketView noPriority = register(UNCONFIGURED);
        jdbc.update("INSERT INTO ticket_resolution_cycles (id, ticket_id, cycle_number, opened_at, created_at,"
                + " created_by, updated_at, updated_by, version) VALUES (?, ?, 1, ?, ?, 'test', ?, 'test', 0)",
                otherCycle, noPriority.id(), Timestamp.from(start), Timestamp.from(start), Timestamp.from(start));
        assertThat(trackings.startCycle(noPriority.id(), otherCycle, null, start).state()).isEqualTo("NOT_CONFIGURED");
    }

    // ---------------------------------------------------------------- AC-4: tracking per cycle, pause rule

    @Test
    void shouldMoveTheClockWithTheTicketLifecycle() {
        SlaPolicyView policy = publish(3600, true, List.of(100));
        TicketView ticket = register(CONFIGURED);
        Instant start = now();
        UUID cycle = cycle(ticket.id(), start);

        SlaTrackingView started = trackings.startCycle(ticket.id(), cycle, CONFIGURED, start);
        assertThat(started.policyId()).isEqualTo(policy.id());
        assertThat(started.state()).isEqualTo("WITHIN_SLA");
        assertThat(started.timingMode()).isEqualTo("CALENDAR");
        assertThat(started.deadlineAt()).isEqualTo(start.plusSeconds(3600));
        assertThat(started.responseDeadlineAt()).isEqualTo(start.plusSeconds(900));
        UUID ticketId = ticket.id();
        assertThatThrownBy(() -> trackings.startCycle(ticketId, cycle, CONFIGURED, start))
                .isInstanceOf(ConflictException.class);

        ticket = move(ticket, TicketStatus.TO_DO);
        ticket = move(ticket, TicketStatus.IN_PROGRESS);
        ticket = move(ticket, TicketStatus.WAITING);
        Map<String, Object> waiting = trackingRow(cycle);
        assertThat(waiting.get("paused_since")).isNotNull();
        ticket = move(ticket, TicketStatus.IN_PROGRESS);
        move(ticket, TicketStatus.RESOLVED);

        Map<String, Object> row = trackingRow(cycle);
        List<Map<String, Object>> history = jdbc.queryForList(
                "SELECT new_status, changed_at FROM ticket_status_history WHERE ticket_id = ? ORDER BY changed_at, id",
                ticket.id());
        assertThat(row.get("first_response_at")).isEqualTo(history.get(1).get("changed_at"));
        assertThat(row.get("investigation_started_at")).isEqualTo(history.get(2).get("changed_at"));
        assertThat(row.get("resolved_at")).isEqualTo(history.get(5).get("changed_at"));
        assertThat(row.get("paused_since")).isNull();
        assertThat(row.get("sla_state")).isEqualTo("RESOLVED_WITHIN_SLA");
        assertThat(row.get("breached_at")).isNull();
        long waitingSeconds = (Long) row.get("waiting_seconds");
        assertThat(((Timestamp) row.get("deadline_at")).toInstant())
                .isEqualTo(start.plusSeconds(3600 + waitingSeconds));
        assertThat((Long) row.get("consumed_seconds")).isBetween(0L, 3600L);

        // A ticket without an open cycle is left alone.
        TicketView untracked = register(CONFIGURED);
        assertThat(trackings.onStatusChanged(untracked.id(), "NEW", "TO_DO", Instant.now())).isEmpty();
    }

    @Test
    void shouldKeepTheVersionACycleStartedWithAndReEvaluateIt() {
        SlaPolicyView v1 = publish(3600, true, List.of());
        TicketView first = register(CONFIGURED);
        Instant firstStart = now();
        UUID firstCycle = cycle(first.id(), firstStart);
        SlaTrackingView a = trackings.startCycle(first.id(), firstCycle, CONFIGURED, firstStart);

        SlaPolicyView v2 = publish(7200, false, List.of());
        TicketView second = register(CONFIGURED);
        Instant secondStart = now();
        UUID secondCycle = cycle(second.id(), secondStart);
        SlaTrackingView b = trackings.startCycle(second.id(), secondCycle, CONFIGURED, secondStart);

        assertThat(a.policyId()).isEqualTo(v1.id());
        assertThat(b.policyId()).isEqualTo(v2.id());
        assertThat(trackingRow(firstCycle).get("policy_id")).isEqualTo(v1.id());
        assertThat(((Timestamp) trackingRow(firstCycle).get("deadline_at")).toInstant())
                .isEqualTo(firstStart.plusSeconds(3600));
        assertThat(((Timestamp) trackingRow(secondCycle).get("deadline_at")).toInstant())
                .isEqualTo(secondStart.plusSeconds(7200));

        SlaStateChange change = trackings.evaluate(a.id());
        assertThat(change.changed()).isFalse();
        assertThat(change.previousState()).isEqualTo("WITHIN_SLA");
        assertThat(change.current().policyId()).isEqualTo(v1.id());
        assertThat(change.current().remainingSeconds()).isBetween(0L, 3600L);
        assertThat(trackingRow(firstCycle).get("last_evaluated_at")).isNotNull();
        assertThatThrownBy(() -> trackings.evaluate(UUID.randomUUID())).isInstanceOf(NotFoundException.class);
    }

    // ---------------------------------------------------------------- helpers

    private SlaPolicyView publish(long target, boolean pauses, List<Integer> escalations) {
        SlaPolicyView view = policies.publish(new PublishSlaPolicyCommand(CONFIGURED, null, " calendar ", 900L, target,
                pauses, 75, 90, escalations));
        policyIds.add(view.id());
        return view;
    }

    private TicketView register(String priority) {
        TicketView ticket = tickets.register(RegisterTicketCommand.quick("EV-" + UUID.randomUUID().toString()
                .substring(0, 12), "SLA " + suffix, priority, Instant.now().minus(1, ChronoUnit.MINUTES)));
        ticketIds.add(ticket.id());
        return ticket;
    }

    private TicketView move(TicketView ticket, TicketStatus target) {
        return tickets.changeStatus(new ChangeTicketStatusCommand(ticket.id(), ticket.version(), target, "to " + target,
                null));
    }

    private UUID cycle(UUID ticketId, Instant openedAt) {
        UUID id = UUID.randomUUID();
        Timestamp at = Timestamp.from(openedAt);
        jdbc.update("INSERT INTO ticket_resolution_cycles (id, ticket_id, cycle_number, opened_at, created_at,"
                + " created_by, updated_at, updated_by, version) VALUES (?, ?, 1, ?, ?, 'test', ?, 'test', 0)",
                id, ticketId, at, at, at);
        return id;
    }

    private static Instant now() {
        return Instant.now().truncatedTo(ChronoUnit.MICROS);
    }

    private Map<String, Object> policyRow(UUID id) {
        return jdbc.queryForMap("SELECT * FROM sla_policies WHERE id = ?", id);
    }

    private Map<String, Object> trackingRow(UUID cycleId) {
        return jdbc.queryForMap("SELECT * FROM sla_tracking WHERE cycle_id = ?", cycleId);
    }

    private void signInAs(String role) {
        Jwt jwt = Jwt.withTokenValue("test-token").header("alg", "ES256").subject("user-" + suffix).build();
        SecurityContextHolder.getContext().setAuthentication(
                new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority("ROLE_" + role))));
    }
}
