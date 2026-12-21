package com.itsupport.commandcenter.investigation.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.itsupport.commandcenter.identity.domain.AppUser;
import com.itsupport.commandcenter.identity.domain.AppUserRepository;
import com.itsupport.commandcenter.identity.domain.Role;
import com.itsupport.commandcenter.identity.domain.TokenHashing;
import com.itsupport.commandcenter.support.MutableClock;
import com.itsupport.commandcenter.support.PostgresTestDatabase;
import com.itsupport.commandcenter.ticket.application.TicketCommandService;
import com.itsupport.commandcenter.ticket.application.TicketView;
import com.itsupport.commandcenter.ticket.application.command.ArchiveTicketCommand;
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
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * TASK-031: investigation endpoints on the full application, the real filter chain and a PostgreSQL
 * Testcontainer. AC-1: a user has a single running session (application check and database index);
 * AC-2: every ticket transition records the time spent in the stage it leaves.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class InvestigationApiIT {

    private static final Instant NOW = Instant.parse("2026-12-21T10:00:00Z");

    @TestConfiguration(proxyBeanMethods = false)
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
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private AppUserRepository users;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private TicketCommandService tickets;
    @Autowired
    private MutableClock clock;

    private final List<UUID> userIds = new ArrayList<>();
    private final List<UUID> ticketIds = new ArrayList<>();
    private final List<UUID> analystIds = new ArrayList<>();
    private String suffix;
    private SignedIn owner;
    private SignedIn analyst;
    private SignedIn viewer;

    private record SignedIn(UUID userId, String token) {
    }

    @BeforeEach
    void signIn() throws Exception {
        clock.set(NOW);
        suffix = UUID.randomUUID().toString().substring(0, 8);
        owner = signIn(Role.OWNER);
        analyst = signIn(Role.ANALYST);
        viewer = signIn(Role.VIEWER);
    }

    @AfterEach
    void cleanUp() {
        SecurityContextHolder.clearContext();
        for (UUID id : ticketIds) {
            jdbc.update("DELETE FROM ticket_investigation_sessions WHERE investigation_id IN"
                    + " (SELECT id FROM ticket_investigations WHERE ticket_id = ?)", id);
            jdbc.update("DELETE FROM ticket_investigations WHERE ticket_id = ?", id);
            jdbc.update("DELETE FROM ticket_time_entries WHERE ticket_id = ?", id);
            jdbc.update("DELETE FROM sla_tracking WHERE ticket_id = ?", id);
            jdbc.update("DELETE FROM ticket_resolution_cycles WHERE ticket_id = ?", id);
            jdbc.update("DELETE FROM ticket_status_history WHERE ticket_id = ?", id);
            jdbc.update("DELETE FROM tickets WHERE id = ?", id);
        }
        for (UUID id : analystIds) {
            jdbc.update("DELETE FROM analysts WHERE id = ?", id);
        }
        for (UUID id : userIds) {
            jdbc.update("UPDATE auth_refresh_tokens SET replaced_by_id = NULL WHERE app_user_id = ?", id);
            jdbc.update("DELETE FROM auth_refresh_tokens WHERE app_user_id = ?", id);
            jdbc.update("DELETE FROM auth_revoked_access_tokens WHERE app_user_id = ?", id);
            jdbc.update("DELETE FROM app_users WHERE id = ?", id);
        }
    }

    // ---------------------------------------------------------------- investigation records (Doc §3.5)

    @Test
    void shouldRecordReadAndChangeAnInvestigationWithItsDocFields() throws Exception {
        TicketView ticket = register();
        String body = investigation("Outlook keeps asking for the password");

        // No resolution cycle yet: the investigation has no cycle to belong to.
        mockMvc.perform(json(post(investigations(ticket.id())), analyst, body)).andExpect(status().isConflict());

        UUID cycle = cycle(ticket.id());
        UUID analystRow = linkAnalyst(analyst.userId());
        mockMvc.perform(json(post(investigations(ticket.id())), viewer, body)).andExpect(status().isForbidden());
        mockMvc.perform(json(post(investigations(ticket.id())), null, body)).andExpect(status().isUnauthorized());
        mockMvc.perform(json(post(investigations(ticket.id())), analyst, "{\"title\":\" \"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(json(post(investigations(UUID.randomUUID())), analyst, body)).andExpect(status().isNotFound());

        ResultActions created = mockMvc.perform(json(post(investigations(ticket.id())), analyst, body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.ticketId").value(ticket.id().toString()))
                .andExpect(jsonPath("$.cycleId").value(cycle.toString()))
                .andExpect(jsonPath("$.analystId").value(analystRow.toString()))
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.title").value("Outlook keeps asking for the password"))
                .andExpect(jsonPath("$.symptoms").value("Prompt every 5 minutes"))
                .andExpect(jsonPath("$.notes").value(nullValue()))
                .andExpect(jsonPath("$.findings").value("Token cache corrupted"))
                .andExpect(jsonPath("$.rootCause").value("Stale credentials"))
                .andExpect(jsonPath("$.actionsTaken").value("Cleared the credential manager"))
                .andExpect(jsonPath("$.startedAt").value(nullValue()))
                .andExpect(jsonPath("$.activeSeconds").value(0))
                .andExpect(jsonPath("$.elapsedSeconds").value(0))
                .andExpect(jsonPath("$.running").value(false))
                .andExpect(jsonPath("$.sessions", hasSize(0)));
        JsonNode investigation = read(created);
        UUID id = UUID.fromString(investigation.get("id").asText());
        assertThat(created.andReturn().getResponse().getHeader(HttpHeaders.LOCATION))
                .endsWith("/api/v1/investigations/" + id);

        mockMvc.perform(authorized(get(investigations(ticket.id())), viewer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(id.toString()));
        mockMvc.perform(authorized(get("/api/v1/investigations/" + id), viewer)).andExpect(status().isOk());
        mockMvc.perform(authorized(get("/api/v1/investigations/" + UUID.randomUUID()), viewer))
                .andExpect(status().isNotFound());

        long version = investigation.get("version").asLong();
        String change = "{\"title\":\"Outlook password prompt\",\"notes\":\"Seen on two laptops\",\"version\":"
                + version + "}";
        mockMvc.perform(json(put("/api/v1/investigations/" + id), viewer, change)).andExpect(status().isForbidden());
        mockMvc.perform(json(put("/api/v1/investigations/" + id), owner, change))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Outlook password prompt"))
                .andExpect(jsonPath("$.notes").value("Seen on two laptops"))
                .andExpect(jsonPath("$.symptoms").value(nullValue()))
                .andExpect(jsonPath("$.version").value(version + 1));
        mockMvc.perform(json(put("/api/v1/investigations/" + id), owner, change)).andExpect(status().isConflict());
    }

    @Test
    void shouldRefuseInvestigationsOnAnArchivedTicket() throws Exception {
        TicketView ticket = register();
        cycle(ticket.id());
        asOwner(() -> tickets.archive(new ArchiveTicketCommand(ticket.id(), ticket.version(), "duplicate", null)));

        mockMvc.perform(json(post(investigations(ticket.id())), analyst, investigation("Late"))).andExpect(
                status().isConflict());
    }

    // ---------------------------------------------------------------- AC-1: single running session per user

    @Test
    void shouldAllowASingleRunningSessionPerUser() throws Exception {
        TicketView ticket = register();
        cycle(ticket.id());
        UUID first = record(ticket.id(), "First");
        UUID second = record(ticket.id(), "Second");

        mockMvc.perform(authorized(get("/api/v1/investigation-sessions/current"), analyst))
                .andExpect(status().isNoContent());
        mockMvc.perform(authorized(post(session(first, "start")), viewer)).andExpect(status().isForbidden());

        mockMvc.perform(authorized(post(session(first, "start")), analyst))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.investigationId").value(first.toString()))
                .andExpect(jsonPath("$.appUserId").value(analyst.userId().toString()))
                .andExpect(jsonPath("$.running").value(true))
                .andExpect(jsonPath("$.endKind").value(nullValue()));
        // The same user cannot run a second session, here or on another investigation.
        mockMvc.perform(authorized(post(session(first, "start")), analyst)).andExpect(status().isConflict());
        mockMvc.perform(authorized(post(session(second, "start")), analyst)).andExpect(status().isConflict());
        // Another user may work at the same time.
        mockMvc.perform(authorized(post(session(second, "start")), owner)).andExpect(status().isOk());
        mockMvc.perform(authorized(get("/api/v1/investigation-sessions/current"), analyst))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.investigationId").value(first.toString()));

        // The database refuses a second running row for the user too (uk_inv_sessions_one_running).
        Timestamp at = Timestamp.from(NOW);
        assertThatThrownBy(() -> jdbc.update("INSERT INTO ticket_investigation_sessions (id, investigation_id,"
                + " app_user_id, started_at, created_at, created_by, updated_at, updated_by)"
                + " VALUES (?, ?, ?, ?, ?, 'test', ?, 'test')", UUID.randomUUID(), second, analyst.userId(), at, at,
                at)).isInstanceOf(DataIntegrityViolationException.class);

        clock.advance(Duration.ofMinutes(5));
        mockMvc.perform(authorized(post(session(second, "pause")), analyst)).andExpect(status().isConflict());
        mockMvc.perform(authorized(post(session(first, "pause")), analyst))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.running").value(false))
                .andExpect(jsonPath("$.endKind").value("PAUSED"))
                .andExpect(jsonPath("$.workedSeconds").value(300));
        // Paused: the user may now work on the other investigation.
        mockMvc.perform(authorized(post(session(second, "start")), analyst)).andExpect(status().isOk());
        mockMvc.perform(authorized(post(session(second, "stop")), analyst))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.endKind").value("STOPPED"));
        mockMvc.perform(authorized(post(session(second, "stop")), analyst)).andExpect(status().isConflict());
        mockMvc.perform(authorized(get("/api/v1/investigation-sessions/current"), analyst))
                .andExpect(status().isNoContent());
        mockMvc.perform(authorized(post(session(UUID.randomUUID(), "start")), analyst)).andExpect(status().isNotFound());

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ticket_investigation_sessions WHERE app_user_id = ?"
                + " AND stopped_at IS NULL", Long.class, analyst.userId())).isZero();
    }

    // ---------------------------------------------------------------- active vs elapsed time, completion

    @Test
    void shouldSumActiveTimeOverSessionsAndCompleteTheInvestigation() throws Exception {
        TicketView ticket = register();
        cycle(ticket.id());
        UUID id = record(ticket.id(), "Printer offline");

        // Access tokens live 10 minutes: the clock stays within that.
        mockMvc.perform(authorized(post(session(id, "start")), analyst)).andExpect(status().isOk());
        clock.advance(Duration.ofMinutes(2));
        mockMvc.perform(authorized(post(session(id, "pause")), analyst)).andExpect(status().isOk());
        clock.advance(Duration.ofMinutes(3));
        mockMvc.perform(authorized(post(session(id, "start")), analyst)).andExpect(status().isOk());
        clock.advance(Duration.ofMinutes(1));
        mockMvc.perform(authorized(post(session(id, "stop")), analyst)).andExpect(status().isOk());
        mockMvc.perform(authorized(post(session(id, "start")), owner)).andExpect(status().isOk());
        clock.advance(Duration.ofMinutes(1));

        JsonNode investigation = read(mockMvc.perform(authorized(get("/api/v1/investigations/" + id), viewer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.startedAt").value(NOW.toString()))
                .andExpect(jsonPath("$.sessions", hasSize(3)))
                .andExpect(jsonPath("$.sessions[0].endKind").value("PAUSED"))
                .andExpect(jsonPath("$.sessions[1].endKind").value("STOPPED"))
                .andExpect(jsonPath("$.sessions[2].running").value(true))
                .andExpect(jsonPath("$.running").value(true))
                // 2 + 1 minutes of the analyst, 1 running minute of the owner.
                .andExpect(jsonPath("$.activeSeconds").value(240))
                // 7 minutes since the first session started.
                .andExpect(jsonPath("$.elapsedSeconds").value(420)));
        long version = investigation.get("version").asLong();

        mockMvc.perform(json(post("/api/v1/investigations/" + id + "/completion"), viewer,
                "{\"version\":" + version + "}")).andExpect(status().isForbidden());
        mockMvc.perform(json(post("/api/v1/investigations/" + id + "/completion"), analyst,
                "{\"version\":" + version + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.completedAt").value(NOW.plus(Duration.ofMinutes(7)).toString()))
                .andExpect(jsonPath("$.running").value(false))
                .andExpect(jsonPath("$.sessions[2].endKind").value("STOPPED"))
                .andExpect(jsonPath("$.activeSeconds").value(240))
                .andExpect(jsonPath("$.elapsedSeconds").value(420));
        mockMvc.perform(authorized(get("/api/v1/investigation-sessions/current"), owner))
                .andExpect(status().isNoContent());

        // Completed: no more work, text changes or second completion.
        clock.advance(Duration.ofMinutes(2));
        mockMvc.perform(authorized(post(session(id, "start")), analyst)).andExpect(status().isConflict());
        mockMvc.perform(json(post("/api/v1/investigations/" + id + "/completion"), analyst,
                "{\"version\":" + (version + 1) + "}")).andExpect(status().isConflict());
        mockMvc.perform(authorized(get("/api/v1/investigations/" + id), viewer))
                .andExpect(jsonPath("$.elapsedSeconds").value(420));
    }

    // ---------------------------------------------------------------- AC-2: time per stage on each transition

    @Test
    void shouldRecordTheTimeSpentInEachStageOnEveryTransition() throws Exception {
        TicketView ticket = register();
        mockMvc.perform(authorized(get(timeEntries(ticket.id())), viewer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].status").value("NEW"))
                .andExpect(jsonPath("$[0].enteredAt").value(NOW.toString()))
                .andExpect(jsonPath("$[0].open").value(true))
                .andExpect(jsonPath("$[0].cycleId").value(nullValue()));
        UUID cycle = cycle(ticket.id());

        // Access tokens live 10 minutes: the clock stays within that.
        clock.advance(Duration.ofMinutes(1));
        TicketView toDo = move(ticket, TicketStatus.TO_DO);
        clock.advance(Duration.ofMinutes(2));
        TicketView inProgress = move(toDo, TicketStatus.IN_PROGRESS);
        clock.advance(Duration.ofMinutes(3));
        TicketView waiting = move(inProgress, TicketStatus.WAITING);
        clock.advance(Duration.ofSeconds(90));

        mockMvc.perform(authorized(get(timeEntries(ticket.id())), viewer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(4)))
                .andExpect(jsonPath("$[0].status").value("NEW"))
                .andExpect(jsonPath("$[0].durationSeconds").value(60))
                .andExpect(jsonPath("$[0].open").value(false))
                .andExpect(jsonPath("$[1].status").value("TO_DO"))
                .andExpect(jsonPath("$[1].cycleId").value(cycle.toString()))
                .andExpect(jsonPath("$[1].enteredAt").value(NOW.plus(Duration.ofMinutes(1)).toString()))
                .andExpect(jsonPath("$[1].exitedAt").value(NOW.plus(Duration.ofMinutes(3)).toString()))
                .andExpect(jsonPath("$[1].durationSeconds").value(120))
                .andExpect(jsonPath("$[2].status").value("IN_PROGRESS"))
                .andExpect(jsonPath("$[2].durationSeconds").value(180))
                .andExpect(jsonPath("$[3].status").value("WAITING"))
                .andExpect(jsonPath("$[3].open").value(true))
                .andExpect(jsonPath("$[3].durationSeconds").value(nullValue()))
                .andExpect(jsonPath("$[3].seconds").value(90));

        // A refused transition records nothing: the entries commit with the status, or not at all.
        assertThatThrownBy(() -> move(waiting, TicketStatus.REOPENED)).isInstanceOf(RuntimeException.class);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ticket_time_entries WHERE ticket_id = ?", Long.class,
                ticket.id())).isEqualTo(4L);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ticket_time_entries WHERE ticket_id = ?"
                + " AND exited_at IS NULL", Long.class, ticket.id())).isOne();
        mockMvc.perform(authorized(get(timeEntries(UUID.randomUUID())), viewer)).andExpect(status().isNotFound());
    }

    // ---------------------------------------------------------------- helpers

    private static String investigations(UUID ticketId) {
        return "/api/v1/tickets/" + ticketId + "/investigations";
    }

    private static String timeEntries(UUID ticketId) {
        return "/api/v1/tickets/" + ticketId + "/time-entries";
    }

    private static String session(UUID investigationId, String action) {
        return "/api/v1/investigations/" + investigationId + "/sessions/" + action;
    }

    private static String investigation(String title) {
        return "{\"title\":\"" + title + "\",\"symptoms\":\"Prompt every 5 minutes\",\"notes\":\"  \","
                + "\"findings\":\"Token cache corrupted\",\"rootCause\":\"Stale credentials\","
                + "\"actionsTaken\":\"Cleared the credential manager\"}";
    }

    private UUID record(UUID ticketId, String title) throws Exception {
        JsonNode created = read(mockMvc.perform(json(post(investigations(ticketId)), analyst, investigation(title)))
                .andExpect(status().isCreated()));
        return UUID.fromString(created.get("id").asText());
    }

    private TicketView register() {
        TicketView ticket = asOwner(() -> tickets.register(RegisterTicketCommand.quick("EV-INV-" + UUID.randomUUID()
                .toString().substring(0, 8), "Investigation " + suffix, "P2", NOW.minus(Duration.ofHours(1)))));
        ticketIds.add(ticket.id());
        return ticket;
    }

    private TicketView move(TicketView ticket, TicketStatus target) {
        return asOwner(() -> tickets.changeStatus(new ChangeTicketStatusCommand(ticket.id(), ticket.version(), target,
                "test", null)));
    }

    private UUID cycle(UUID ticketId) {
        UUID id = UUID.randomUUID();
        Timestamp at = Timestamp.from(NOW);
        jdbc.update("INSERT INTO ticket_resolution_cycles (id, ticket_id, cycle_number, opened_at,"
                + " created_at, created_by, updated_at, updated_by, version)"
                + " VALUES (?, ?, 1, ?, ?, 'test', ?, 'test', 0)", id, ticketId, at, at, at);
        return id;
    }

    private UUID linkAnalyst(UUID appUserId) {
        UUID id = UUID.randomUUID();
        Timestamp at = Timestamp.from(NOW);
        jdbc.update("INSERT INTO analysts (id, app_user_id, full_name, is_active, created_at, created_by,"
                + " updated_at, updated_by, version) VALUES (?, ?, ?, true, ?, 'test', ?, 'test', 0)", id, appUserId,
                "Analyst " + suffix, at, at);
        analystIds.add(id);
        return id;
    }

    private <T> T asOwner(Supplier<T> action) {
        Jwt jwt = Jwt.withTokenValue("test-token").header("alg", "ES256").subject("owner-" + suffix).build();
        SecurityContextHolder.getContext().setAuthentication(
                new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority("ROLE_OWNER"))));
        try {
            return action.get();
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private JsonNode read(ResultActions result) throws Exception {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsString());
    }

    private MockHttpServletRequestBuilder authorized(MockHttpServletRequestBuilder request, SignedIn user) {
        return user == null ? request : request.header(HttpHeaders.AUTHORIZATION, "Bearer " + user.token());
    }

    private MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, SignedIn user, String body) {
        return authorized(request, user).contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private SignedIn signIn(Role role) throws Exception {
        String username = role.name().toLowerCase() + "-" + UUID.randomUUID().toString().substring(0, 8);
        String password = TokenHashing.newRawToken();
        AppUser user = users.save(AppUser.create(UUID.randomUUID(), username, passwordEncoder.encode(password),
                "Investigation " + role.name(), role, "UTC", false));
        userIds.add(user.getId());
        String body = objectMapper.writeValueAsString(Map.of("username", username, "password", password));
        ResultActions login = mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(body)).andExpect(status().isOk());
        String token = objectMapper.readTree(login.andReturn().getResponse().getContentAsString())
                .get("accessToken").asText();
        return new SignedIn(user.getId(), token);
    }
}
