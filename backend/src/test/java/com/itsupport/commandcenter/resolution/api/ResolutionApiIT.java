package com.itsupport.commandcenter.resolution.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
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
import com.itsupport.commandcenter.shared.error.DomainRuleViolationException;
import com.itsupport.commandcenter.sla.application.SlaPolicyCommandService;
import com.itsupport.commandcenter.sla.application.SlaTrackingCommandService;
import com.itsupport.commandcenter.sla.application.command.PublishSlaPolicyCommand;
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
 * TASK-033: resolution cycles and immutable resolutions on the full application, the real filter
 * chain and a PostgreSQL Testcontainer. Registration opens cycle 1; ResolveTicket (the transition to
 * RESOLVED) closes it and records the resolution with its durations and SLA outcome. AC-1: there is
 * no update or delete path for resolutions; AC-2: a correction is a new row that supersedes the old.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ResolutionApiIT {

    private static final Instant NOW = Instant.parse("2026-12-22T10:00:00Z");
    private static final Instant RECEIVED = NOW.minus(Duration.ofMinutes(30));
    private static final String CONFIGURED = "P2";
    private static final String UNCONFIGURED = "P5";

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
    private SlaPolicyCommandService policies;
    @Autowired
    private SlaTrackingCommandService trackings;
    @Autowired
    private MutableClock clock;

    private final List<UUID> userIds = new ArrayList<>();
    private final List<UUID> ticketIds = new ArrayList<>();
    private final List<UUID> policyIds = new ArrayList<>();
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
            // One statement: PostgreSQL checks the supersedes_id chain at the end of it.
            jdbc.update("DELETE FROM ticket_resolutions WHERE ticket_id = ?", id);
            jdbc.update("DELETE FROM sla_tracking WHERE ticket_id = ?", id);
            jdbc.update("DELETE FROM ticket_time_entries WHERE ticket_id = ?", id);
            jdbc.update("DELETE FROM ticket_resolution_cycles WHERE ticket_id = ?", id);
            jdbc.update("DELETE FROM ticket_status_history WHERE ticket_id = ?", id);
            jdbc.update("DELETE FROM tickets WHERE id = ?", id);
        }
        for (UUID id : policyIds) {
            jdbc.update("DELETE FROM sla_policies WHERE id = ?", id);
        }
        for (UUID id : userIds) {
            jdbc.update("UPDATE auth_refresh_tokens SET replaced_by_id = NULL WHERE app_user_id = ?", id);
            jdbc.update("DELETE FROM auth_refresh_tokens WHERE app_user_id = ?", id);
            jdbc.update("DELETE FROM auth_revoked_access_tokens WHERE app_user_id = ?", id);
            jdbc.update("DELETE FROM app_users WHERE id = ?", id);
        }
    }

    // ---------------------------------------------------------------- cycles and ResolveTicket

    @Test
    void shouldOpenCycleOneOnRegistrationAtTheReceivedInstant() throws Exception {
        TicketView ticket = register(UNCONFIGURED);

        mockMvc.perform(authorized(get(cycles(ticket.id())), viewer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].cycleNumber").value(1))
                .andExpect(jsonPath("$[0].openedAt").value(RECEIVED.toString()))
                .andExpect(jsonPath("$[0].open").value(true))
                .andExpect(jsonPath("$[0].closedAt").value(nullValue()))
                .andExpect(jsonPath("$[0].reopenReason").value(nullValue()))
                .andExpect(jsonPath("$[0].durationSeconds").value(1_800))
                .andExpect(jsonPath("$[0].slaOutcome").value(nullValue()))
                .andExpect(jsonPath("$[0].resolutions", hasSize(0)))
                .andExpect(jsonPath("$[0].serverTime").value(NOW.toString()));
        // The first stage interval already belongs to the cycle (the cycle opens first).
        assertThat(jdbc.queryForObject("SELECT cycle_id FROM ticket_time_entries WHERE ticket_id = ?", UUID.class,
                ticket.id())).isEqualTo(openCycle(ticket.id()));
        mockMvc.perform(authorized(get(cycles(UUID.randomUUID())), viewer)).andExpect(status().isNotFound());
        mockMvc.perform(get(cycles(ticket.id()))).andExpect(status().isUnauthorized());
    }

    @Test
    void shouldResolveIntoTheCycleWithItsDurationsAndSlaOutcome() throws Exception {
        UUID policy = asOwner(() -> policies.publish(new PublishSlaPolicyCommand(CONFIGURED, null, "CALENDAR", null,
                3_600L, true, 75, 90, List.of())).id());
        policyIds.add(policy);
        // The version must already be in effect when the cycle starts (at the received instant).
        jdbc.update("UPDATE sla_policies SET effective_from = ? WHERE id = ?",
                Timestamp.from(RECEIVED.minus(Duration.ofDays(1))), policy);
        TicketView ticket = register(CONFIGURED);
        UUID cycle = openCycle(ticket.id());
        // No production code starts the SLA clock of a cycle yet (open point): the test starts it.
        asOwner(() -> trackings.startCycle(ticket.id(), cycle, CONFIGURED, RECEIVED));

        clock.advance(Duration.ofMinutes(2));
        TicketView inProgress = move(ticket, TicketStatus.IN_PROGRESS, "Looking at it");
        clock.advance(Duration.ofMinutes(3));

        // Resolving needs a summary: refused, and nothing is written.
        assertThatThrownBy(() -> move(inProgress, TicketStatus.RESOLVED, " "))
                .isInstanceOf(DomainRuleViolationException.class);
        assertThat(count("SELECT COUNT(*) FROM ticket_resolutions WHERE ticket_id = ?", ticket.id())).isZero();

        move(inProgress, TicketStatus.RESOLVED, "Restarted the VPN client");
        Instant resolvedAt = NOW.plus(Duration.ofMinutes(5));

        mockMvc.perform(authorized(get(cycles(ticket.id())), viewer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(cycle.toString()))
                .andExpect(jsonPath("$[0].open").value(false))
                .andExpect(jsonPath("$[0].closedAt").value(resolvedAt.toString()))
                // 30 minutes before registration + 5 minutes of work.
                .andExpect(jsonPath("$[0].durationSeconds").value(2_100))
                .andExpect(jsonPath("$[0].slaOutcome").value("RESOLVED_WITHIN_SLA"))
                .andExpect(jsonPath("$[0].resolutions", hasSize(1)))
                .andExpect(jsonPath("$[0].resolutions[0].summary").value("Restarted the VPN client"))
                .andExpect(jsonPath("$[0].resolutions[0].resolvedAt").value(resolvedAt.toString()))
                .andExpect(jsonPath("$[0].resolutions[0].resolvedBy").value("owner-" + suffix))
                .andExpect(jsonPath("$[0].resolutions[0].calendarSeconds").value(2_100))
                // CALENDAR policy without waiting: the SLA clock consumed the same seconds.
                .andExpect(jsonPath("$[0].resolutions[0].businessSeconds").value(2_100))
                .andExpect(jsonPath("$[0].resolutions[0].slaOutcome").value("RESOLVED_WITHIN_SLA"))
                .andExpect(jsonPath("$[0].resolutions[0].supersedesId").value(nullValue()))
                .andExpect(jsonPath("$[0].resolutions[0].current").value(true));
        Map<String, Object> tracking = jdbc.queryForMap("SELECT sla_state, consumed_seconds FROM sla_tracking"
                + " WHERE cycle_id = ?", cycle);
        assertThat(tracking.get("sla_state")).isEqualTo("RESOLVED_WITHIN_SLA");
        assertThat(tracking.get("consumed_seconds")).isEqualTo(2_100L);
    }

    @Test
    void shouldRecordNothingWhenAnArchivedResolvedTicketIsRestoredOrHasNoOpenCycle() {
        TicketView ticket = register(UNCONFIGURED);
        TicketView resolved = move(ticket, TicketStatus.RESOLVED, "Replaced the cable");
        assertThat(count("SELECT COUNT(*) FROM ticket_resolutions WHERE ticket_id = ?", ticket.id())).isOne();
        assertThat(jdbc.queryForObject("SELECT sla_outcome FROM ticket_resolutions WHERE ticket_id = ?", String.class,
                ticket.id())).isEqualTo("NOT_CONFIGURED");
        assertThat(jdbc.queryForObject("SELECT business_seconds FROM ticket_resolutions WHERE ticket_id = ?",
                Long.class, ticket.id())).isNull();

        // Archive and unarchive back to RESOLVED: the ticket is not resolved again.
        TicketView archived = asOwner(() -> tickets.archive(new ArchiveTicketCommand(ticket.id(), resolved.version(),
                "done", null)));
        TicketView restored = asOwner(() -> tickets.unarchive(new ArchiveTicketCommand(ticket.id(),
                archived.version(), "needed", null)));
        assertThat(restored.status()).isEqualTo("RESOLVED");
        assertThat(count("SELECT COUNT(*) FROM ticket_resolutions WHERE ticket_id = ?", ticket.id())).isOne();

        // Reopening opens the next cycle only with TASK-035: resolving again records no second row.
        TicketView reopened = move(restored, TicketStatus.REOPENED, "Still failing");
        move(reopened, TicketStatus.RESOLVED, "Replaced the cable again");
        assertThat(count("SELECT COUNT(*) FROM ticket_resolutions WHERE ticket_id = ?", ticket.id())).isOne();
        assertThat(count("SELECT COUNT(*) FROM ticket_resolution_cycles WHERE ticket_id = ?", ticket.id())).isOne();
    }

    // ---------------------------------------------------------------- AC-1: no update/delete path

    @Test
    void shouldOfferNoUpdateOrDeletePathForResolutions() throws Exception {
        TicketView ticket = register(UNCONFIGURED);
        move(ticket, TicketStatus.RESOLVED, "Cleared the DNS cache");
        UUID resolution = resolutionIds(ticket.id()).get(0);
        String body = "{\"summary\":\"changed\"}";

        for (MockHttpServletRequestBuilder request : List.of(put(resolutionPath(resolution)),
                patch(resolutionPath(resolution)), delete(resolutionPath(resolution)),
                delete(cycles(ticket.id())), put(cycles(ticket.id())))) {
            mockMvc.perform(json(request, owner, body)).andExpect(status().isMethodNotAllowed());
        }
        mockMvc.perform(authorized(get(resolutionPath(resolution)), viewer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.summary").value("Cleared the DNS cache"))
                .andExpect(jsonPath("$.current").value(true));
        mockMvc.perform(authorized(get(resolutionPath(UUID.randomUUID())), viewer)).andExpect(status().isNotFound());
        assertThat(jdbc.queryForObject("SELECT summary FROM ticket_resolutions WHERE id = ?", String.class,
                resolution)).isEqualTo("Cleared the DNS cache");
    }

    // ---------------------------------------------------------------- AC-2: corrections supersede

    @Test
    void shouldRecordACorrectionAsANewRowThatSupersedesTheOldOne() throws Exception {
        TicketView ticket = register(UNCONFIGURED);
        move(ticket, TicketStatus.RESOLVED, "Cleared the DNS cache");
        UUID original = resolutionIds(ticket.id()).get(0);
        String correction = "{\"summary\":\"Renewed the DHCP lease\",\"rootCause\":\"Expired lease\","
                + "\"solution\":\"ipconfig /renew\"}";

        mockMvc.perform(json(post(corrections(original)), viewer, correction)).andExpect(status().isForbidden());
        mockMvc.perform(json(post(corrections(original)), null, correction)).andExpect(status().isUnauthorized());
        mockMvc.perform(json(post(corrections(original)), analyst, "{\"summary\":\" \"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(json(post(corrections(UUID.randomUUID())), analyst, correction))
                .andExpect(status().isNotFound());

        ResultActions created = mockMvc.perform(json(post(corrections(original)), analyst, correction))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.supersedesId").value(original.toString()))
                .andExpect(jsonPath("$.current").value(true))
                .andExpect(jsonPath("$.summary").value("Renewed the DHCP lease"))
                .andExpect(jsonPath("$.rootCause").value("Expired lease"))
                .andExpect(jsonPath("$.solution").value("ipconfig /renew"))
                .andExpect(jsonPath("$.resolvedBy").value("owner-" + suffix))
                .andExpect(jsonPath("$.createdBy").value(analyst.userId().toString()))
                .andExpect(jsonPath("$.slaOutcome").value("NOT_CONFIGURED"));
        UUID second = UUID.fromString(read(created).get("id").asText());
        assertThat(created.andReturn().getResponse().getHeader(HttpHeaders.LOCATION))
                .endsWith("/api/v1/resolutions/" + second);

        // The corrected row is untouched, and can be corrected only once.
        Map<String, Object> old = jdbc.queryForMap("SELECT * FROM ticket_resolutions WHERE id = ?", original);
        assertThat(old.get("summary")).isEqualTo("Cleared the DNS cache");
        assertThat(old.get("root_cause")).isNull();
        assertThat(old.get("supersedes_id")).isNull();
        mockMvc.perform(json(post(corrections(original)), analyst, correction)).andExpect(status().isConflict());
        mockMvc.perform(authorized(get(resolutionPath(original)), viewer))
                .andExpect(jsonPath("$.current").value(false))
                .andExpect(jsonPath("$.supersededById").value(second.toString()));

        // The newest row can be corrected in turn: the history is a chain.
        UUID third = UUID.fromString(read(mockMvc.perform(json(post(corrections(second)), owner,
                "{\"summary\":\"Renewed the lease and fixed the scope\"}")).andExpect(status().isCreated()))
                .get("id").asText());

        mockMvc.perform(authorized(get(cycles(ticket.id())), viewer))
                .andExpect(jsonPath("$[0].resolutions", hasSize(3)))
                .andExpect(jsonPath("$[0].resolutions[*].id",
                        contains(original.toString(), second.toString(), third.toString())))
                .andExpect(jsonPath("$[0].resolutions[*].current", contains(false, false, true)))
                .andExpect(jsonPath("$[0].resolutions[2].supersedesId").value(second.toString()))
                .andExpect(jsonPath("$[0].resolutions[2].summary").value("Renewed the lease and fixed the scope"))
                .andExpect(jsonPath("$[0].slaOutcome").value("NOT_CONFIGURED"));
        assertThat(count("SELECT COUNT(*) FROM ticket_resolutions WHERE ticket_id = ?", ticket.id())).isEqualTo(3L);
        // The database refuses a second row superseding the same one too (uk_resolutions_supersedes).
        Timestamp at = Timestamp.from(NOW);
        assertThatThrownBy(() -> jdbc.update("INSERT INTO ticket_resolutions (id, cycle_id, ticket_id, supersedes_id,"
                + " resolved_at, resolved_by, summary, calendar_seconds, sla_outcome, created_at, created_by)"
                + " VALUES (?, ?, ?, ?, ?, 'test', 'dup', 0, 'NOT_CONFIGURED', ?, 'test')", UUID.randomUUID(),
                openOrLastCycle(ticket.id()), ticket.id(), original, at, at))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
    }

    @Test
    void shouldRefuseCorrectionsOnAnArchivedTicket() throws Exception {
        TicketView ticket = register(UNCONFIGURED);
        TicketView resolved = move(ticket, TicketStatus.RESOLVED, "Swapped the port");
        asOwner(() -> tickets.archive(new ArchiveTicketCommand(ticket.id(), resolved.version(), "done", null)));
        UUID resolution = resolutionIds(ticket.id()).get(0);

        mockMvc.perform(json(post(corrections(resolution)), analyst, "{\"summary\":\"Swapped the switch\"}"))
                .andExpect(status().isConflict());
        assertThat(count("SELECT COUNT(*) FROM ticket_resolutions WHERE ticket_id = ?", ticket.id())).isOne();
    }

    // ---------------------------------------------------------------- helpers

    private static String cycles(UUID ticketId) {
        return "/api/v1/tickets/" + ticketId + "/resolution-cycles";
    }

    private static String resolutionPath(UUID id) {
        return "/api/v1/resolutions/" + id;
    }

    private static String corrections(UUID id) {
        return resolutionPath(id) + "/corrections";
    }

    private TicketView register(String priority) {
        TicketView ticket = asOwner(() -> tickets.register(RegisterTicketCommand.quick("EV-RES-" + UUID.randomUUID()
                .toString().substring(0, 8), "Resolution " + suffix, priority, RECEIVED)));
        ticketIds.add(ticket.id());
        return ticket;
    }

    private TicketView move(TicketView ticket, TicketStatus target, String reason) {
        return asOwner(() -> tickets.changeStatus(new ChangeTicketStatusCommand(ticket.id(), ticket.version(), target,
                reason, null)));
    }

    private UUID openCycle(UUID ticketId) {
        return jdbc.queryForObject("SELECT id FROM ticket_resolution_cycles WHERE ticket_id = ? AND closed_at IS NULL",
                UUID.class, ticketId);
    }

    private UUID openOrLastCycle(UUID ticketId) {
        return jdbc.queryForObject("SELECT id FROM ticket_resolution_cycles WHERE ticket_id = ?"
                + " ORDER BY cycle_number DESC LIMIT 1", UUID.class, ticketId);
    }

    private List<UUID> resolutionIds(UUID ticketId) {
        return jdbc.queryForList("SELECT id FROM ticket_resolutions WHERE ticket_id = ? ORDER BY created_at, id",
                UUID.class, ticketId);
    }

    private long count(String sql, UUID id) {
        Long value = jdbc.queryForObject(sql, Long.class, id);
        return value == null ? 0 : value;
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
                "Resolution " + role.name(), role, "UTC", false));
        userIds.add(user.getId());
        String body = objectMapper.writeValueAsString(Map.of("username", username, "password", password));
        ResultActions login = mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(body)).andExpect(status().isOk());
        String token = objectMapper.readTree(login.andReturn().getResponse().getContentAsString())
                .get("accessToken").asText();
        return new SignedIn(user.getId(), token);
    }
}
