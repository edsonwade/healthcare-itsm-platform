package com.itsupport.commandcenter.ticket.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.itsupport.commandcenter.shared.error.ConflictException;
import com.itsupport.commandcenter.shared.error.DomainRuleViolationException;
import com.itsupport.commandcenter.shared.error.NotFoundException;
import com.itsupport.commandcenter.support.PostgresTestDatabase;
import com.itsupport.commandcenter.ticket.application.command.ArchiveTicketCommand;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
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
 * TASK-020: the ticket lifecycle through the application services, on the real schema (PostgreSQL
 * Testcontainer, ddl-auto=validate). Checks the rows actually written to {@code tickets} and
 * {@code ticket_status_history}, the published events, versions and method security.
 */
@SpringBootTest
@ActiveProfiles("test")
@RecordApplicationEvents
class TicketLifecycleIT {

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        PostgresTestDatabase.registerDataSource(registry);
    }

    @Autowired
    private TicketCommandService commands;
    @Autowired
    private TicketQueryService queries;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private ApplicationEvents events;

    private final List<UUID> tickets = new ArrayList<>();
    private final List<UUID> categories = new ArrayList<>();
    private String suffix;

    @BeforeEach
    void signIn() {
        suffix = UUID.randomUUID().toString().substring(0, 8);
        signInAs("ANALYST");
    }

    @AfterEach
    void cleanUp() {
        SecurityContextHolder.clearContext();
        for (UUID id : tickets) {
            jdbc.update("DELETE FROM ticket_time_entries WHERE ticket_id = ?", id);
            jdbc.update("DELETE FROM sla_tracking WHERE ticket_id = ?", id);
            jdbc.update("DELETE FROM ticket_resolutions WHERE ticket_id = ?", id);
            jdbc.update("DELETE FROM ticket_resolution_cycles WHERE ticket_id = ?", id);
            jdbc.update("DELETE FROM ticket_status_history WHERE ticket_id = ?", id);
            jdbc.update("DELETE FROM tickets WHERE id = ?", id);
        }
        for (int i = categories.size() - 1; i >= 0; i--) {
            jdbc.update("DELETE FROM ticket_categories WHERE id = ?", categories.get(i));
        }
    }

    // ---------------------------------------------------------------- AC-2: one history row per transition

    @Test
    void shouldWriteOneHistoryRowPerTransitionWithActorReasonAndTimestamps() {
        Instant received = Instant.now().minus(1, ChronoUnit.HOURS).truncatedTo(ChronoUnit.MICROS);
        TicketView ticket = register(received);
        UUID id = ticket.id();
        assertThat(ticket.status()).isEqualTo("NEW");
        assertThat(ticket.version()).isZero();
        assertThat(historyRows(id)).hasSize(1);

        List<TicketStatus> path = List.of(TicketStatus.TO_DO, TicketStatus.IN_PROGRESS, TicketStatus.WAITING,
                TicketStatus.RESOLVED, TicketStatus.REOPENED, TicketStatus.IN_PROGRESS, TicketStatus.RESOLVED,
                TicketStatus.ARCHIVED);
        TicketStatus previous = TicketStatus.NEW;
        for (TicketStatus target : path) {
            ticket = commands.changeStatus(new ChangeTicketStatusCommand(id, ticket.version(), target,
                    "to " + target, "note " + target));
            assertThat(ticket.status()).isEqualTo(target.name());

            List<Map<String, Object>> rows = historyRows(id);
            Map<String, Object> last = rows.get(rows.size() - 1);
            assertThat(last.get("previous_status")).isEqualTo(previous.name());
            assertThat(last.get("new_status")).isEqualTo(target.name());
            assertThat(last.get("reason")).isEqualTo("to " + target);
            assertThat(last.get("change_note")).isEqualTo("note " + target);
            assertThat(last.get("changed_by")).isEqualTo("user-" + suffix);
            assertThat(last.get("created_by")).isEqualTo("user-" + suffix);
            previous = target;
        }
        ticket = commands.unarchive(new ArchiveTicketCommand(id, ticket.version(), "Archived by mistake", null));

        List<Map<String, Object>> rows = historyRows(id);
        assertThat(rows).hasSize(1 + path.size() + 1);
        assertThat(rows.get(0).get("previous_status")).isNull();
        assertThat(rows.get(0).get("new_status")).isEqualTo("NEW");
        assertThat(rows).extracting(row -> row.get("new_status")).containsExactly("NEW", "TO_DO", "IN_PROGRESS",
                "WAITING", "RESOLVED", "REOPENED", "IN_PROGRESS", "RESOLVED", "ARCHIVED", "RESOLVED");

        Map<String, Object> stored = jdbc.queryForMap("SELECT * FROM tickets WHERE id = ?", id);
        assertThat(stored.get("status")).isEqualTo("RESOLVED");
        assertThat(stored.get("archived_at")).isNull();
        assertThat(stored.get("status_before_archive")).isNull();
        assertThat(((Timestamp) stored.get("received_at")).toInstant()).isEqualTo(received);
        assertThat(stored.get("first_response_at")).isEqualTo(rows.get(1).get("changed_at"));
        assertThat(stored.get("investigation_at")).isEqualTo(rows.get(2).get("changed_at"));
        assertThat(stored.get("resolved_at")).isEqualTo(rows.get(7).get("changed_at"));
        assertThat(stored.get("version")).isEqualTo(ticket.version());
        assertThat(ticket.version()).isEqualTo(path.size() + 1L);

        assertThat(queries.statusHistory(id))
                .extracting(TicketStatusHistoryView::newStatus)
                .containsExactly("NEW", "TO_DO", "IN_PROGRESS", "WAITING", "RESOLVED", "REOPENED", "IN_PROGRESS",
                        "RESOLVED", "ARCHIVED", "RESOLVED");
        assertThat(events.stream(TicketCreated.class)).hasSize(1);
        assertThat(events.stream(TicketStatusChanged.class))
                .extracting(TicketStatusChanged::to)
                .containsExactly(TicketStatus.TO_DO, TicketStatus.IN_PROGRESS, TicketStatus.WAITING,
                        TicketStatus.RESOLVED, TicketStatus.REOPENED, TicketStatus.IN_PROGRESS, TicketStatus.RESOLVED,
                        TicketStatus.ARCHIVED, TicketStatus.RESOLVED);
    }

    @Test
    void shouldStoreTheArchiveStateTheDatabaseConstraintExpects() {
        TicketView ticket = register(Instant.now().minus(1, ChronoUnit.HOURS));

        ticket = commands.archive(new ArchiveTicketCommand(ticket.id(), ticket.version(), "Duplicate", null));

        Map<String, Object> stored = jdbc.queryForMap("SELECT * FROM tickets WHERE id = ?", ticket.id());
        assertThat(stored.get("status")).isEqualTo("ARCHIVED");
        assertThat(stored.get("status_before_archive")).isEqualTo("NEW");
        assertThat(stored.get("archived_at")).isNotNull();
        assertThat(ticket.allowedTargets()).isEmpty();
    }

    // ---------------------------------------------------------------- refusals write nothing

    @Test
    void shouldRefuseForbiddenAndSameStateMovesWithoutWritingAnything() {
        TicketView ticket = register(Instant.now().minus(1, ChronoUnit.HOURS));
        UUID id = ticket.id();
        long version = ticket.version();

        for (TicketStatus target : List.of(TicketStatus.NEW, TicketStatus.REOPENED)) {
            assertThatThrownBy(() -> commands.changeStatus(
                    new ChangeTicketStatusCommand(id, version, target, "why", null)))
                    .isInstanceOf(ConflictException.class);
        }
        assertThatThrownBy(() -> commands.unarchive(new ArchiveTicketCommand(id, version, null, null)))
                .isInstanceOf(ConflictException.class);

        assertThat(historyRows(id)).hasSize(1);
        assertThat(queries.ticket(id).version()).isEqualTo(version);
        assertThat(events.stream(TicketStatusChanged.class)).isEmpty();
    }

    @Test
    void shouldRequireAReasonToReopen() {
        TicketView ticket = register(Instant.now().minus(1, ChronoUnit.HOURS));
        UUID id = ticket.id();
        long registered = ticket.version();
        // Resolving needs a summary too (TASK-033): refused without one, nothing written.
        assertThatThrownBy(() -> commands.changeStatus(
                new ChangeTicketStatusCommand(id, registered, TicketStatus.RESOLVED, null, null)))
                .isInstanceOf(DomainRuleViolationException.class);
        assertThat(historyRows(id)).hasSize(1);
        ticket = commands.changeStatus(new ChangeTicketStatusCommand(id, ticket.version(),
                TicketStatus.RESOLVED, "Fixed", null));
        long version = ticket.version();

        assertThatThrownBy(() -> commands.changeStatus(
                new ChangeTicketStatusCommand(id, version, TicketStatus.REOPENED, " ", null)))
                .isInstanceOf(DomainRuleViolationException.class);

        assertThat(historyRows(id)).hasSize(2);
        assertThat(queries.ticket(id).status()).isEqualTo("RESOLVED");
    }

    @Test
    void shouldRefuseAStaleVersion() {
        TicketView ticket = register(Instant.now().minus(1, ChronoUnit.HOURS));
        UUID id = ticket.id();
        long read = ticket.version();
        commands.changeStatus(new ChangeTicketStatusCommand(id, read, TicketStatus.TO_DO, null, null));

        assertThatThrownBy(() -> commands.changeStatus(
                new ChangeTicketStatusCommand(id, read, TicketStatus.IN_PROGRESS, null, null)))
                .isInstanceOf(ConflictException.class)
                .hasMessage("The ticket was changed by someone else. Reload it and try again.");
        assertThat(historyRows(id)).hasSize(2);
    }

    @Test
    void shouldRefuseADuplicateEasyVistaReference() {
        register(Instant.now().minus(1, ChronoUnit.HOURS));

        assertThatThrownBy(() -> commands.register(
                RegisterTicketCommand.quick(" EV-" + suffix + " ", "Other", "P3", Instant.now())))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void shouldCheckTheClassificationWithTheCatalog() {
        UUID network = category(null, "Network");
        UUID vpn = category(network, "VPN");
        UUID hardware = category(null, "Hardware");

        TicketView ticket = commands.register(new RegisterTicketCommand("EV-" + suffix, "VPN down", "P2",
                Instant.now(), " details ", null, "Ana", network, vpn, null, null, null));
        tickets.add(ticket.id());
        assertThat(ticket.categoryId()).isEqualTo(network);
        assertThat(ticket.subcategoryId()).isEqualTo(vpn);
        assertThat(ticket.description()).isEqualTo("details");

        assertThatThrownBy(() -> commands.register(new RegisterTicketCommand("EV2-" + suffix, "s", "P2",
                Instant.now(), null, null, null, hardware, vpn, null, null, null)))
                .isInstanceOf(DomainRuleViolationException.class)
                .hasMessage("The subcategory does not belong to the category.");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM tickets WHERE easyvista_reference = ?", Long.class,
                "EV2-" + suffix)).isZero();
    }

    @Test
    void shouldReportUnknownTickets() {
        UUID unknown = UUID.randomUUID();
        assertThatThrownBy(() -> queries.ticket(unknown)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> queries.statusHistory(unknown)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> commands.changeStatus(
                new ChangeTicketStatusCommand(unknown, 0, TicketStatus.TO_DO, null, null)))
                .isInstanceOf(NotFoundException.class);
    }

    // ---------------------------------------------------------------- method security

    @Test
    void shouldLetOwnerAndAnalystChangeTicketsButNotViewer() {
        signInAs("OWNER");
        TicketView ticket = register(Instant.now().minus(1, ChronoUnit.HOURS));
        UUID id = ticket.id();
        long version = ticket.version();

        signInAs("VIEWER");
        assertThatThrownBy(() -> commands.changeStatus(
                new ChangeTicketStatusCommand(id, version, TicketStatus.TO_DO, null, null)))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> commands.register(
                RegisterTicketCommand.quick("EVV-" + suffix, "s", "P1", Instant.now())))
                .isInstanceOf(AccessDeniedException.class);

        assertThat(historyRows(id)).hasSize(1);
        assertThat(queries.ticket(id).status()).isEqualTo("NEW");
    }

    // ---------------------------------------------------------------- helpers

    private TicketView register(Instant receivedAt) {
        TicketView ticket = commands.register(
                RegisterTicketCommand.quick("EV-" + suffix, "VPN down", "P2", receivedAt));
        tickets.add(ticket.id());
        return ticket;
    }

    private List<Map<String, Object>> historyRows(UUID ticketId) {
        return jdbc.queryForList("SELECT * FROM ticket_status_history WHERE ticket_id = ? ORDER BY changed_at, id",
                ticketId);
    }

    private UUID category(UUID parentId, String name) {
        UUID id = UUID.randomUUID();
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("INSERT INTO ticket_categories (id, parent_id, name, is_active, sort_order, created_at,"
                + " created_by, updated_at, updated_by, version) VALUES (?, ?, ?, TRUE, 1, ?, 'test', ?, 'test', 0)",
                id, parentId, name + "-" + suffix, now, now);
        categories.add(id);
        return id;
    }

    private void signInAs(String role) {
        Jwt jwt = Jwt.withTokenValue("test-token").header("alg", "ES256").subject("user-" + suffix).build();
        SecurityContextHolder.getContext().setAuthentication(
                new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority("ROLE_" + role))));
    }
}
