package com.itsupport.commandcenter.sla.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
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
import com.itsupport.commandcenter.support.PostgresTestDatabase;
import com.itsupport.commandcenter.ticket.application.TicketCommandService;
import com.itsupport.commandcenter.ticket.application.TicketView;
import com.itsupport.commandcenter.ticket.application.command.ChangeTicketStatusCommand;
import com.itsupport.commandcenter.ticket.application.command.RegisterTicketCommand;
import com.itsupport.commandcenter.ticket.domain.TicketStatus;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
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
 * TASK-027: SLA endpoints on the full application, the real filter chain and a PostgreSQL
 * Testcontainer: every role reads, only the owner writes policies and calendars, and the live SLA
 * of a ticket carries the countdown fields of SLA_ARCHITECTURE.md §6.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SlaApiIT {

    private static final String POLICIES = "/api/v1/sla/policies";
    private static final String CALENDARS = "/api/v1/sla/calendars";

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

    private final List<UUID> userIds = new ArrayList<>();
    private final List<UUID> ticketIds = new ArrayList<>();
    private final List<UUID> policyIds = new ArrayList<>();
    private final List<UUID> calendarIds = new ArrayList<>();
    private String suffix;
    private String owner;
    private String analyst;
    private String viewer;

    @BeforeEach
    void signIn() throws Exception {
        suffix = UUID.randomUUID().toString().substring(0, 8);
        owner = token(Role.OWNER);
        analyst = token(Role.ANALYST);
        viewer = token(Role.VIEWER);
    }

    @AfterEach
    void cleanUp() {
        SecurityContextHolder.clearContext();
        for (UUID id : ticketIds) {
            jdbc.update("DELETE FROM sla_tracking WHERE ticket_id = ?", id);
            jdbc.update("DELETE FROM ticket_time_entries WHERE ticket_id = ?", id);
            jdbc.update("DELETE FROM ticket_resolutions WHERE ticket_id = ?", id);
            jdbc.update("DELETE FROM ticket_resolution_cycles WHERE ticket_id = ?", id);
            jdbc.update("DELETE FROM ticket_status_history WHERE ticket_id = ?", id);
            jdbc.update("DELETE FROM tickets WHERE id = ?", id);
        }
        for (UUID id : policyIds) {
            jdbc.update("DELETE FROM sla_policies WHERE id = ?", id);
        }
        for (UUID id : calendarIds) {
            jdbc.update("DELETE FROM sla_calendar_working_hours WHERE calendar_id = ?", id);
            jdbc.update("DELETE FROM sla_calendar_holidays WHERE calendar_id = ?", id);
            jdbc.update("DELETE FROM sla_calendars WHERE id = ?", id);
        }
        for (UUID id : userIds) {
            jdbc.update("UPDATE auth_refresh_tokens SET replaced_by_id = NULL WHERE app_user_id = ?", id);
            jdbc.update("DELETE FROM auth_refresh_tokens WHERE app_user_id = ?", id);
            jdbc.update("DELETE FROM auth_revoked_access_tokens WHERE app_user_id = ?", id);
            jdbc.update("DELETE FROM app_users WHERE id = ?", id);
        }
    }

    // ---------------------------------------------------------------- policies: AC-2 owner-only writes

    @Test
    void shouldLetEveryRoleReadPoliciesAndOnlyTheOwnerPublishOrRetireThem() throws Exception {
        String body = policy("P2", null, "CALENDAR", 3600, 75, 90, "[50,100]");
        mockMvc.perform(json(put(POLICIES), analyst, body)).andExpect(status().isForbidden());
        mockMvc.perform(json(put(POLICIES), viewer, body)).andExpect(status().isForbidden());
        mockMvc.perform(json(put(POLICIES), null, body)).andExpect(status().isUnauthorized());

        JsonNode first = read(mockMvc.perform(json(put(POLICIES), owner, body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.timingMode").value("CALENDAR"))
                .andExpect(jsonPath("$.targetResolutionSeconds").value(3600))
                .andExpect(jsonPath("$.escalationThresholds", hasSize(2))));
        UUID firstId = track(first);
        JsonNode second = read(mockMvc.perform(json(put(POLICIES), owner,
                policy("P2", null, "CALENDAR", 7200, 60, 80, "[]"))).andExpect(status().isOk()));
        UUID secondId = track(second);

        mockMvc.perform(authorized(get(POLICIES + "/" + firstId), viewer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
        List<String> active = ids(read(mockMvc.perform(authorized(get(POLICIES), viewer)).andExpect(status().isOk())));
        assertThat(active).contains(secondId.toString()).doesNotContain(firstId.toString());
        List<String> all = ids(read(mockMvc.perform(authorized(get(POLICIES + "?includeInactive=true"), analyst))
                .andExpect(status().isOk())));
        assertThat(all).contains(firstId.toString(), secondId.toString());

        mockMvc.perform(authorized(delete(POLICIES + "/" + secondId), analyst)).andExpect(status().isForbidden());
        mockMvc.perform(authorized(delete(POLICIES + "/" + secondId), owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
        mockMvc.perform(authorized(get(POLICIES + "/" + UUID.randomUUID()), owner)).andExpect(status().isNotFound());
    }

    @Test
    void shouldAnswerInvalidPoliciesWith400Or422() throws Exception {
        mockMvc.perform(json(put(POLICIES), owner, policy("P9", null, "CALENDAR", 3600, 75, 90, "[]")))
                .andExpect(status().isBadRequest());
        mockMvc.perform(json(put(POLICIES), owner, policy("P2", null, "WEEKLY", 3600, 75, 90, "[]")))
                .andExpect(status().isBadRequest());
        mockMvc.perform(json(put(POLICIES), owner, policy("P2", null, "CALENDAR", 0, 75, 90, "[]")))
                .andExpect(status().isBadRequest());
        mockMvc.perform(json(put(POLICIES), owner, "{\"priorityCode\":\"P2\",\"timingMode\":\"CALENDAR\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(json(put(POLICIES), owner, policy("P2", null, "CALENDAR", 3600, 90, 75, "[]")))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(json(put(POLICIES), owner, policy("P2", null, "BUSINESS", 3600, 75, 90, "[]")))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(json(put(POLICIES), owner, policy("P2", null, "CALENDAR", 3600, 75, 90, "[100,50]")))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(json(put(POLICIES), owner, policy("P2", UUID.randomUUID(), "BUSINESS", 3600, 75, 90, "[]")))
                .andExpect(status().isNotFound());
    }

    // ---------------------------------------------------------------- calendars: AC-2 owner-only writes

    @Test
    void shouldLetEveryRoleReadCalendarsAndOnlyTheOwnerCreateOrSaveThem() throws Exception {
        String body = calendar("Office " + suffix, "Europe/Lisbon", false,
                "[{\"day\":\"MONDAY\",\"start\":\"09:00\",\"end\":\"13:00\"},"
                        + "{\"day\":\"MONDAY\",\"start\":\"14:00\",\"end\":\"18:00\"}]",
                "[{\"date\":\"2026-12-25\",\"description\":\"Christmas\",\"recurringYearly\":true}]", null);
        mockMvc.perform(json(post(CALENDARS), viewer, body)).andExpect(status().isForbidden());
        mockMvc.perform(json(post(CALENDARS), analyst, body)).andExpect(status().isForbidden());

        ResultActions created = mockMvc.perform(json(post(CALENDARS), owner, body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Office " + suffix))
                .andExpect(jsonPath("$.zoneId").value("Europe/Lisbon"))
                .andExpect(jsonPath("$.defaultCalendar").value(false))
                .andExpect(jsonPath("$.workingHours", hasSize(2)))
                .andExpect(jsonPath("$.workingHours[0].day").value("MONDAY"))
                .andExpect(jsonPath("$.workingHours[0].start").value("09:00"))
                .andExpect(jsonPath("$.holidays[0].date").value("2026-12-25"))
                .andExpect(jsonPath("$.holidays[0].recurringYearly").value(true));
        JsonNode calendar = read(created);
        UUID id = UUID.fromString(calendar.get("id").asText());
        calendarIds.add(id);
        assertThat(created.andReturn().getResponse().getHeader(HttpHeaders.LOCATION)).endsWith(CALENDARS + "/" + id);
        long version = calendar.get("version").asLong();

        mockMvc.perform(authorized(get(CALENDARS + "/" + id), viewer)).andExpect(status().isOk())
                .andExpect(jsonPath("$.workingHours", hasSize(2)));
        mockMvc.perform(authorized(get(CALENDARS), viewer)).andExpect(status().isOk());

        // Saving replaces windows and holidays; the same day may be reused.
        String saved = calendar("Office " + suffix + " B", "Europe/Lisbon", false,
                "[{\"day\":\"MONDAY\",\"start\":\"08:00\",\"end\":\"24:00\"}]", "[]", version);
        mockMvc.perform(json(put(CALENDARS + "/" + id), analyst, saved)).andExpect(status().isForbidden());
        mockMvc.perform(json(put(CALENDARS + "/" + id), owner, saved))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Office " + suffix + " B"))
                .andExpect(jsonPath("$.workingHours", hasSize(1)))
                .andExpect(jsonPath("$.workingHours[0].end").value("24:00"))
                .andExpect(jsonPath("$.holidays", hasSize(0)));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sla_calendar_working_hours WHERE calendar_id = ?",
                Long.class, id)).isEqualTo(1L);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sla_calendar_holidays WHERE calendar_id = ?",
                Long.class, id)).isZero();

        // Stale version, duplicate name, unknown calendar.
        mockMvc.perform(json(put(CALENDARS + "/" + id), owner, saved)).andExpect(status().isConflict());
        mockMvc.perform(json(post(CALENDARS), owner, calendar("office " + suffix + " b", "UTC", false, "[]", "[]",
                null)))
                .andExpect(status().isConflict());
        mockMvc.perform(json(put(CALENDARS + "/" + UUID.randomUUID()), owner, saved)).andExpect(status().isNotFound());
    }

    @Test
    void shouldAnswerInvalidCalendarsWith400Or422AndMoveTheDefaultFlag() throws Exception {
        mockMvc.perform(json(post(CALENDARS), owner, calendar("Bad " + suffix, "Mars/Olympus", false, "[]", "[]", null)))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(json(post(CALENDARS), owner, calendar("Bad " + suffix, "UTC", false,
                "[{\"day\":\"MONDAY\",\"start\":\"09:00\",\"end\":\"13:00\"},"
                        + "{\"day\":\"MONDAY\",\"start\":\"12:00\",\"end\":\"14:00\"}]", "[]", null)))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(json(post(CALENDARS), owner, calendar("Bad " + suffix, "UTC", false,
                "[{\"day\":\"MONDAY\",\"start\":\"13:00\",\"end\":\"09:00\"}]", "[]", null)))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(json(post(CALENDARS), owner, calendar("Bad " + suffix, "UTC", false, "[]",
                "[{\"date\":\"2026-12-25\"},{\"date\":\"2026-12-25\"}]", null)))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(json(post(CALENDARS), owner, calendar("Bad " + suffix, "UTC", false,
                "[{\"day\":\"FUNDAY\",\"start\":\"09:00\",\"end\":\"13:00\"}]", "[]", null)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(json(post(CALENDARS), owner, "{\"name\":\"\"}")).andExpect(status().isBadRequest());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sla_calendars WHERE name = ?", Long.class,
                "Bad " + suffix)).isZero();

        UUID first = createCalendar("First " + suffix, true, "[]");
        UUID second = createCalendar("Second " + suffix, true, "[]");
        assertThat(jdbc.queryForObject("SELECT is_default FROM sla_calendars WHERE id = ?", Boolean.class, first))
                .isFalse();
        assertThat(jdbc.queryForObject("SELECT is_default FROM sla_calendars WHERE id = ?", Boolean.class, second))
                .isTrue();
    }

    // ---------------------------------------------------------------- GET /tickets/{id}/sla

    @Test
    void shouldGiveTheLiveSlaOfATicketWithItsCountdownFields() throws Exception {
        mockMvc.perform(authorized(get("/api/v1/tickets/" + UUID.randomUUID() + "/sla"), viewer))
                .andExpect(status().isNotFound());

        // No policy when the cycle started: tracked as NOT_CONFIGURED.
        TicketView unconfigured = register("P1");
        mockMvc.perform(authorized(get("/api/v1/tickets/" + unconfigured.id() + "/sla"), viewer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.current.state").value("NOT_CONFIGURED"))
                .andExpect(jsonPath("$.current.policyId").value(nullValue()))
                .andExpect(jsonPath("$.current.deadlineAt").value(nullValue()))
                .andExpect(jsonPath("$.previousCycles", hasSize(0)));
        // A ticket registered before its SLA was tracked has no tracking row.
        jdbc.update("DELETE FROM sla_tracking WHERE ticket_id = ?", unconfigured.id());
        mockMvc.perform(authorized(get("/api/v1/tickets/" + unconfigured.id() + "/sla"), viewer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ticketId").value(unconfigured.id().toString()))
                .andExpect(jsonPath("$.current").value(nullValue()))
                .andExpect(jsonPath("$.clockRunning").value(false))
                .andExpect(jsonPath("$.previousCycles", hasSize(0)))
                .andExpect(jsonPath("$.serverTime").isNotEmpty());

        // Every day, all day, in UTC: the clock is counting now and next stops at midnight.
        UUID calendarId = createCalendar("All day " + suffix, false, allWeek());
        UUID policyId = track(read(mockMvc.perform(json(put(POLICIES), owner, policy("P1", calendarId, "BUSINESS",
                86_400, 75, 90, "[]"))).andExpect(status().isOk())));
        // The version must already be in effect when the ticket was received (3 hours ago).
        jdbc.update("UPDATE sla_policies SET effective_from = ? WHERE id = ?",
                Timestamp.from(Instant.now().minus(1, ChronoUnit.DAYS)), policyId);

        // Registration, resolution and reopening drive the cycles and their clocks.
        TicketView ticket = register("P1");
        UUID firstCycle = openCycle(ticket.id());
        TicketView resolved = asOwner(() -> tickets.changeStatus(new ChangeTicketStatusCommand(ticket.id(),
                ticket.version(), TicketStatus.RESOLVED, "fixed", null)));
        asOwner(() -> tickets.changeStatus(new ChangeTicketStatusCommand(ticket.id(), resolved.version(),
                TicketStatus.REOPENED, "came back", null)));
        UUID secondCycle = openCycle(ticket.id());
        assertThat(secondCycle).isNotEqualTo(firstCycle);
        Instant secondStart = jdbc.queryForObject("SELECT opened_at FROM ticket_resolution_cycles WHERE id = ?",
                Timestamp.class, secondCycle).toInstant();

        JsonNode sla = read(mockMvc.perform(authorized(get("/api/v1/tickets/" + ticket.id() + "/sla"), viewer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.current.cycleId").value(secondCycle.toString()))
                .andExpect(jsonPath("$.current.state").value("WITHIN_SLA"))
                .andExpect(jsonPath("$.current.timingMode").value("BUSINESS"))
                .andExpect(jsonPath("$.current.paused").value(false))
                .andExpect(jsonPath("$.clockRunning").value(true))
                .andExpect(jsonPath("$.previousCycles", hasSize(1)))
                .andExpect(jsonPath("$.previousCycles[0].cycleId").value(firstCycle.toString()))
                .andExpect(jsonPath("$.previousCycles[0].state").value("RESOLVED_WITHIN_SLA")));
        Instant serverTime = Instant.parse(sla.get("serverTime").asText());
        JsonNode current = sla.get("current");
        assertThat(Instant.parse(current.get("deadlineAt").asText())).isEqualTo(secondStart.plusSeconds(86_400));
        long remaining = current.get("remainingSeconds").asLong();
        long consumed = current.get("consumedSeconds").asLong();
        assertThat(remaining + consumed).isEqualTo(86_400);
        // The new cycle has the full target; the three hours of the first one stay with it.
        assertThat(consumed).isBetween(0L, 120L);
        assertThat(sla.get("previousCycles").get(0).get("consumedSeconds").asLong()).isBetween(10_800L, 10_920L);
        assertThat(current.get("consumedPct").asInt()).isEqualTo((int) (consumed * 100 / 86_400));
        assertThat(Instant.parse(sla.get("nextWorkingTransitionAt").asText())).isEqualTo(
                LocalDate.ofInstant(serverTime, ZoneOffset.UTC).plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant());
    }

    // ---------------------------------------------------------------- helpers

    private static String policy(String priority, UUID calendarId, String mode, long target, int warning, int critical,
            String escalations) {
        return "{\"priorityCode\":\"" + priority + "\",\"calendarId\":" + (calendarId == null ? "null"
                : "\"" + calendarId + "\"") + ",\"timingMode\":\"" + mode + "\",\"targetResponseSeconds\":null,"
                + "\"targetResolutionSeconds\":" + target + ",\"waitingPausesClock\":true,\"warningPct\":" + warning
                + ",\"criticalPct\":" + critical + ",\"escalationThresholds\":" + escalations + "}";
    }

    private static String calendar(String name, String zone, boolean isDefault, String hours, String holidays,
            Long version) {
        return "{\"name\":\"" + name + "\",\"zoneId\":\"" + zone + "\",\"defaultCalendar\":" + isDefault
                + ",\"workingHours\":" + hours + ",\"holidays\":" + holidays + ",\"version\":" + version + "}";
    }

    private static String allWeek() {
        List<String> days = new ArrayList<>();
        for (String day : List.of("MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY", "SATURDAY", "SUNDAY")) {
            days.add("{\"day\":\"" + day + "\",\"start\":\"00:00\",\"end\":\"24:00\"}");
        }
        return "[" + String.join(",", days) + "]";
    }

    private UUID createCalendar(String name, boolean isDefault, String hours) throws Exception {
        JsonNode created = read(mockMvc.perform(json(post(CALENDARS), owner,
                calendar(name, "UTC", isDefault, hours, "[]", null))).andExpect(status().isCreated()));
        UUID id = UUID.fromString(created.get("id").asText());
        calendarIds.add(id);
        return id;
    }

    private UUID track(JsonNode policy) {
        UUID id = UUID.fromString(policy.get("id").asText());
        policyIds.add(id);
        return id;
    }

    private static List<String> ids(JsonNode array) {
        List<String> ids = new ArrayList<>();
        array.forEach(node -> ids.add(node.get("id").asText()));
        return ids;
    }

    private TicketView register(String priority) {
        TicketView ticket = asOwner(() -> tickets.register(RegisterTicketCommand.quick("EV-API-" + UUID.randomUUID()
                .toString().substring(0, 8), "SLA API " + suffix, priority, Instant.now().minus(3, ChronoUnit.HOURS))));
        ticketIds.add(ticket.id());
        return ticket;
    }

    private UUID openCycle(UUID ticketId) {
        return jdbc.queryForObject("SELECT id FROM ticket_resolution_cycles WHERE ticket_id = ? AND closed_at IS NULL",
                UUID.class, ticketId);
    }

    private <T> T asOwner(java.util.function.Supplier<T> action) {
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

    private MockHttpServletRequestBuilder authorized(MockHttpServletRequestBuilder request, String token) {
        return token == null ? request : request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
    }

    private MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String token, String body) {
        return authorized(request, token).contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private String token(Role role) throws Exception {
        String username = role.name().toLowerCase() + "-" + UUID.randomUUID().toString().substring(0, 8);
        String password = TokenHashing.newRawToken();
        AppUser user = users.save(AppUser.create(UUID.randomUUID(), username, passwordEncoder.encode(password),
                "SLA " + role.name(), role, "UTC", false));
        userIds.add(user.getId());
        String body = objectMapper.writeValueAsString(Map.of("username", username, "password", password));
        ResultActions login = mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(body)).andExpect(status().isOk());
        return objectMapper.readTree(login.andReturn().getResponse().getContentAsString()).get("accessToken").asText();
    }
}
