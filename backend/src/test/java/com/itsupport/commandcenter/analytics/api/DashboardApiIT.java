package com.itsupport.commandcenter.analytics.api;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.itsupport.commandcenter.identity.domain.AppUser;
import com.itsupport.commandcenter.identity.domain.AppUserRepository;
import com.itsupport.commandcenter.identity.domain.Role;
import com.itsupport.commandcenter.identity.domain.TokenHashing;
import com.itsupport.commandcenter.support.MutableClock;
import com.itsupport.commandcenter.support.PostgresTestDatabase;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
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
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * TASK-017: {@code GET /api/v1/dashboard} on the full application and a PostgreSQL Testcontainer.
 * Every figure is checked against a fixture written straight into the tables (the ticket APIs do
 * not exist yet); the expected values are worked out by hand in the comments of {@link #seed()}.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class DashboardApiIT {

    private static final Instant NOW = Instant.parse("2026-12-15T12:00:00Z");
    private static final String DASHBOARD = "/api/v1/dashboard";
    private static final String P1_ID = "01938f00-0000-7000-8000-000000000001";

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
    private MutableClock clock;
    @Autowired
    private JdbcTemplate jdbc;

    /** Rows written by the current test, as (table, id), removed in reverse order afterwards. */
    private final List<String[]> created = new ArrayList<>();

    private UUID t1;
    private UUID t2;
    private UUID t3;
    private UUID t4;

    @BeforeEach
    void seedFixture() {
        clock.set(NOW);
        seed();
    }

    @AfterEach
    void removeFixture() {
        for (int i = created.size() - 1; i >= 0; i--) {
            String[] row = created.get(i);
            UUID id = UUID.fromString(row[1]);
            if ("app_users".equals(row[0])) {
                jdbc.update("UPDATE auth_refresh_tokens SET replaced_by_id = NULL WHERE app_user_id = ?", id);
                jdbc.update("DELETE FROM auth_refresh_tokens WHERE app_user_id = ?", id);
                jdbc.update("DELETE FROM auth_revoked_access_tokens WHERE app_user_id = ?", id);
            }
            jdbc.update("DELETE FROM " + row[0] + " WHERE id = ?", id);
        }
        created.clear();
    }

    // ---------------------------------------------------------------- every KPI, no filter

    @Test
    void shouldReturnEveryKpiOfTheFixtureWithoutFilters() throws Exception {
        String token = token(Role.ANALYST, "UTC");

        dashboard(token, "")
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(jsonPath("$.filters.from").value(nullValue()))
                .andExpect(jsonPath("$.filters.to").value(nullValue()))
                .andExpect(jsonPath("$.filters.priorities", hasSize(0)))
                .andExpect(jsonPath("$.filters.timeZone").value("UTC"))
                // T1..T8
                .andExpect(jsonPath("$.tickets.total").value(8))
                // T2
                .andExpect(jsonPath("$.tickets.investigating").value(1))
                // T1, T6 (archived from RESOLVED), T8
                .andExpect(jsonPath("$.tickets.resolved").value(3))
                // T3 (cycle 2)
                .andExpect(jsonPath("$.tickets.reopened").value(1))
                // T3 REOPENED, T4 NEW, T5 TO_DO
                .andExpect(jsonPath("$.tickets.pendingAction").value(3))
                // T2 APPROACHING + T4 CRITICAL; T3 BREACHED; T7 is archived and left out
                .andExpect(jsonPath("$.sla.approaching").value(2))
                .andExpect(jsonPath("$.sla.critical").value(1))
                .andExpect(jsonPath("$.sla.breached").value(1))
                // R1, R6b within; R3 outside; R8 not configured; R6a superseded
                .andExpect(jsonPath("$.sla.resolvedWithinSla").value(2))
                .andExpect(jsonPath("$.sla.resolvedOutsideSla").value(1))
                .andExpect(jsonPath("$.sla.compliancePct").value(66.7))
                // (86400 + 3600 + 14400 + 1800) / 4
                .andExpect(jsonPath("$.resolution.count").value(4))
                .andExpect(jsonPath("$.resolution.averageSeconds").value(26550))
                // 12 months ending with the current month; T8/R8 (2025) are before the window
                .andExpect(jsonPath("$.monthlyActivity", hasSize(12)))
                .andExpect(jsonPath("$.monthlyActivity[0].month").value("2026-01"))
                .andExpect(jsonPath("$.monthlyActivity[0].received").value(0))
                .andExpect(jsonPath("$.monthlyActivity[9].month").value("2026-10"))
                .andExpect(jsonPath("$.monthlyActivity[9].received").value(1))
                .andExpect(jsonPath("$.monthlyActivity[9].resolved").value(1))
                .andExpect(jsonPath("$.monthlyActivity[10].month").value("2026-11"))
                .andExpect(jsonPath("$.monthlyActivity[10].received").value(2))
                .andExpect(jsonPath("$.monthlyActivity[10].resolved").value(1))
                .andExpect(jsonPath("$.monthlyActivity[11].month").value("2026-12"))
                .andExpect(jsonPath("$.monthlyActivity[11].received").value(4))
                .andExpect(jsonPath("$.monthlyActivity[11].resolved").value(1))
                // earliest deadline first
                .andExpect(jsonPath("$.slaRisks", hasSize(3)))
                .andExpect(jsonPath("$.slaRisks[0].ticketId").value(t3.toString()))
                .andExpect(jsonPath("$.slaRisks[0].easyvistaReference").value("EV-T3"))
                .andExpect(jsonPath("$.slaRisks[0].priority").value("P1"))
                .andExpect(jsonPath("$.slaRisks[0].slaState").value("BREACHED"))
                .andExpect(jsonPath("$.slaRisks[0].deadlineAt").value("2026-12-01T00:00:00Z"))
                .andExpect(jsonPath("$.slaRisks[1].ticketId").value(t4.toString()))
                .andExpect(jsonPath("$.slaRisks[1].slaState").value("CRITICAL"))
                .andExpect(jsonPath("$.slaRisks[2].ticketId").value(t2.toString()))
                .andExpect(jsonPath("$.slaRisks[2].slaState").value("APPROACHING"))
                // Hardware: T3, T4, T8; Network/VPN: T1, T2; Network: T6; T5, T7 have none
                .andExpect(jsonPath("$.commonProblems", hasSize(3)))
                .andExpect(jsonPath("$.commonProblems[0].category").value("Hardware"))
                .andExpect(jsonPath("$.commonProblems[0].subcategory").value(nullValue()))
                .andExpect(jsonPath("$.commonProblems[0].count").value(3))
                .andExpect(jsonPath("$.commonProblems[1].category").value("Network"))
                .andExpect(jsonPath("$.commonProblems[1].subcategory").value("VPN"))
                .andExpect(jsonPath("$.commonProblems[1].count").value(2))
                .andExpect(jsonPath("$.commonProblems[2].category").value("Network"))
                .andExpect(jsonPath("$.commonProblems[2].subcategory").value(nullValue()))
                .andExpect(jsonPath("$.commonProblems[2].count").value(1))
                // R3, R6b, R8 share a summary (case/spacing differ); R6b is the latest wording
                .andExpect(jsonPath("$.frequentSolutions", hasSize(2)))
                .andExpect(jsonPath("$.frequentSolutions[0].summary").value("Replaced cable"))
                .andExpect(jsonPath("$.frequentSolutions[0].count").value(3))
                .andExpect(jsonPath("$.frequentSolutions[1].summary").value("Restarted VPN client"))
                .andExpect(jsonPath("$.frequentSolutions[1].count").value(1))
                // latest monthly snapshot (all analysts); the analyst-specific one is ignored
                .andExpect(jsonPath("$.performanceScore.periodStart").value("2026-11-01"))
                .andExpect(jsonPath("$.performanceScore.periodEnd").value("2026-12-01"))
                .andExpect(jsonPath("$.performanceScore.overallScore").value(80.5))
                .andExpect(jsonPath("$.resolutionTrends", hasSize(2)))
                .andExpect(jsonPath("$.resolutionTrends[0].periodStart").value("2026-10-01"))
                .andExpect(jsonPath("$.resolutionTrends[0].overallScore").value(70.0))
                .andExpect(jsonPath("$.resolutionTrends[0].slaCompliancePct").value(100.0))
                .andExpect(jsonPath("$.resolutionTrends[0].averageResolutionSeconds").value(86400))
                .andExpect(jsonPath("$.resolutionTrends[0].resolvedCount").value(1))
                .andExpect(jsonPath("$.resolutionTrends[1].periodStart").value("2026-11-01"))
                .andExpect(jsonPath("$.resolutionTrends[1].overallScore").value(80.5))
                .andExpect(jsonPath("$.resolutionTrends[1].reopenedCount").value(1));
    }

    // ---------------------------------------------------------------- filters, server-side

    @Test
    void shouldApplyDateAndPriorityFiltersOnTheServer() throws Exception {
        String token = token(Role.ANALYST, "UTC");

        // November, P1 only: T3 received 2026-11-20, R3 resolved 2026-11-21.
        dashboard(token, "?from=2026-11-01&to=2026-11-30&priority=P1")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.filters.from").value("2026-11-01"))
                .andExpect(jsonPath("$.filters.to").value("2026-11-30"))
                .andExpect(jsonPath("$.filters.priorities[0]").value("P1"))
                .andExpect(jsonPath("$.tickets.total").value(1))
                .andExpect(jsonPath("$.tickets.investigating").value(0))
                .andExpect(jsonPath("$.tickets.resolved").value(0))
                .andExpect(jsonPath("$.tickets.reopened").value(1))
                .andExpect(jsonPath("$.tickets.pendingAction").value(1))
                .andExpect(jsonPath("$.sla.approaching").value(0))
                .andExpect(jsonPath("$.sla.breached").value(1))
                .andExpect(jsonPath("$.sla.resolvedWithinSla").value(0))
                .andExpect(jsonPath("$.sla.resolvedOutsideSla").value(1))
                .andExpect(jsonPath("$.sla.compliancePct").value(0.0))
                .andExpect(jsonPath("$.resolution.count").value(1))
                .andExpect(jsonPath("$.resolution.averageSeconds").value(3600))
                .andExpect(jsonPath("$.monthlyActivity", hasSize(1)))
                .andExpect(jsonPath("$.monthlyActivity[0].month").value("2026-11"))
                .andExpect(jsonPath("$.monthlyActivity[0].received").value(1))
                .andExpect(jsonPath("$.monthlyActivity[0].resolved").value(1))
                .andExpect(jsonPath("$.slaRisks", hasSize(1)))
                .andExpect(jsonPath("$.slaRisks[0].ticketId").value(t3.toString()))
                .andExpect(jsonPath("$.commonProblems", hasSize(1)))
                .andExpect(jsonPath("$.commonProblems[0].category").value("Hardware"))
                .andExpect(jsonPath("$.frequentSolutions", hasSize(1)))
                .andExpect(jsonPath("$.frequentSolutions[0].summary").value("replaced CABLE"))
                .andExpect(jsonPath("$.performanceScore.periodStart").value("2026-11-01"))
                .andExpect(jsonPath("$.resolutionTrends", hasSize(1)));

        // Two priorities, no dates: T2, T6 (P2) and T4, T5 (P3).
        dashboard(token, "?priority=P2&priority=P3")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.filters.priorities[0]").value("P2"))
                .andExpect(jsonPath("$.filters.priorities[1]").value("P3"))
                .andExpect(jsonPath("$.tickets.total").value(4))
                .andExpect(jsonPath("$.resolution.count").value(1))
                .andExpect(jsonPath("$.resolution.averageSeconds").value(14400))
                .andExpect(jsonPath("$.sla.approaching").value(2))
                .andExpect(jsonPath("$.sla.breached").value(0));
    }

    @Test
    void shouldReadTheDatesAsCalendarDaysOfTheUsersTimeZone() throws Exception {
        // 1 December in UTC holds T4 (08:00Z); in Honolulu (UTC-10) it runs 10:00Z-10:00Z and holds T5.
        dashboard(token(Role.ANALYST, "UTC"), "?from=2026-12-01&to=2026-12-01")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tickets.total").value(1))
                .andExpect(jsonPath("$.commonProblems[0].category").value("Hardware"));

        dashboard(token(Role.ANALYST, "Pacific/Honolulu"), "?from=2026-12-01&to=2026-12-01")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.filters.timeZone").value("Pacific/Honolulu"))
                .andExpect(jsonPath("$.tickets.total").value(1))
                .andExpect(jsonPath("$.tickets.pendingAction").value(1))
                .andExpect(jsonPath("$.commonProblems", hasSize(0)));
    }

    @Test
    void shouldReturnZerosAndEmptyListsForAPeriodWithoutData() throws Exception {
        dashboard(token(Role.ANALYST, "UTC"), "?from=2030-01-01&to=2030-01-31")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tickets.total").value(0))
                .andExpect(jsonPath("$.tickets.pendingAction").value(0))
                .andExpect(jsonPath("$.sla.approaching").value(0))
                .andExpect(jsonPath("$.sla.breached").value(0))
                .andExpect(jsonPath("$.sla.compliancePct").value(nullValue()))
                .andExpect(jsonPath("$.resolution.count").value(0))
                .andExpect(jsonPath("$.resolution.averageSeconds").value(nullValue()))
                .andExpect(jsonPath("$.monthlyActivity", hasSize(1)))
                .andExpect(jsonPath("$.monthlyActivity[0].received").value(0))
                .andExpect(jsonPath("$.slaRisks", hasSize(0)))
                .andExpect(jsonPath("$.commonProblems", hasSize(0)))
                .andExpect(jsonPath("$.frequentSolutions", hasSize(0)))
                .andExpect(jsonPath("$.resolutionTrends", hasSize(0)));
    }

    @Test
    void shouldShowAtMostTheLastTwentyFourMonths() throws Exception {
        dashboard(token(Role.ANALYST, "UTC"), "?from=2020-01-01&to=2026-12-31")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tickets.total").value(8))
                .andExpect(jsonPath("$.monthlyActivity", hasSize(24)))
                .andExpect(jsonPath("$.monthlyActivity[0].month").value("2025-01"))
                .andExpect(jsonPath("$.monthlyActivity[23].month").value("2026-12"))
                // T8 and R8 fall in June 2025, inside the window
                .andExpect(jsonPath("$.monthlyActivity[5].month").value("2025-06"))
                .andExpect(jsonPath("$.monthlyActivity[5].received").value(1))
                .andExpect(jsonPath("$.monthlyActivity[5].resolved").value(1));
    }

    // ---------------------------------------------------------------- invalid filters

    @Test
    void shouldRejectMalformedOrInconsistentFilters() throws Exception {
        String token = token(Role.ANALYST, "UTC");

        dashboard(token, "?from=2026-13-01")
                .andExpect(status().isBadRequest())
                .andExpect(header().string(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_PROBLEM_JSON_VALUE))
                .andExpect(jsonPath("$.type").value("urn:itsupport:problem:bad-request"));
        dashboard(token, "?priority=P9")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.type").value("urn:itsupport:problem:bad-request"))
                .andExpect(jsonPath("$.errors[0].message").value("must be one of P1, P2, P3, P4, P5"));
        dashboard(token, "?from=2026-12-02&to=2026-12-01")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value("The start date must be on or before the end date."));
    }

    // ---------------------------------------------------------------- security

    @Test
    void shouldRequireASignedInUserAndLetEveryRoleRead() throws Exception {
        mockMvc.perform(get(DASHBOARD)).andExpect(status().isUnauthorized());

        for (Role role : Role.values()) {
            dashboard(token(role, "UTC"), "").andExpect(status().isOk())
                    .andExpect(jsonPath("$.tickets.total").value(8));
        }
        mockMvc.perform(post(DASHBOARD).header(HttpHeaders.AUTHORIZATION, "Bearer " + token(Role.VIEWER, "UTC")))
                .andExpect(status().isForbidden());
    }

    @Test
    void shouldBeRefusedWhileThePasswordChangeIsPending() throws Exception {
        dashboard(loginToken(Role.OWNER, "UTC", true), "").andExpect(status().isForbidden());
    }

    // ---------------------------------------------------------------- fixture

    /**
     * Now = 2026-12-15T12:00Z. Categories: Network (sub VPN), Hardware.
     *
     * <pre>
     * T1 P1 RESOLVED        Network/VPN  rcv 2026-10-05  R1  2026-10-06 86400s WITHIN  "Restarted VPN client"
     * T2 P2 IN_PROGRESS     Network/VPN  rcv 2026-11-10  open cycle APPROACHING deadline 2026-12-16
     * T3 P1 REOPENED        Hardware     rcv 2026-11-20  R3  2026-11-21 3600s OUTSIDE "replaced  CABLE";
     *                                                    cycle 2 open, BREACHED deadline 2026-12-01
     * T4 P3 NEW             Hardware     rcv 2026-12-01T08:00Z  open cycle CRITICAL deadline 2026-12-15T18:00Z
     * T5 P3 TO_DO           -            rcv 2026-12-02T05:00Z (1 Dec in Honolulu)
     * T6 P2 ARCHIVED<-RES.  Network      rcv 2026-12-03  R6a 7200s WITHIN superseded by R6b 2026-12-04 14400s
     *                                                    WITHIN "Replaced cable"
     * T7 P4 ARCHIVED<-WAIT. -            rcv 2026-12-05  open cycle BREACHED (archived: not a risk)
     * T8 P5 RESOLVED        Hardware     rcv 2025-06-15  R8  2025-06-16 1800s NOT_CONFIGURED " Replaced cable "
     * Snapshots (all analysts, MONTH): 2026-10 score 70.00, 2026-11 score 80.50; one analyst-specific 99.00.
     * </pre>
     */
    private void seed() {
        UUID network = category(null, "Network");
        UUID vpn = category(network, "VPN");
        UUID hardware = category(null, "Hardware");
        UUID policy = policy();

        t1 = ticket("EV-T1", "P1", "RESOLVED", null, "2026-10-05T10:00:00Z", network, vpn);
        UUID c1 = cycle(t1, 1, "2026-10-05T10:00:00Z", "2026-10-06T10:00:00Z");
        resolution(c1, t1, null, "2026-10-06T10:00:00Z", 86400, "RESOLVED_WITHIN_SLA", "Restarted VPN client");

        t2 = ticket("EV-T2", "P2", "IN_PROGRESS", null, "2026-11-10T09:00:00Z", network, vpn);
        UUID c2 = cycle(t2, 1, "2026-11-10T09:00:00Z", null);
        tracking(c2, t2, policy, "APPROACHING", "2026-12-16T09:00:00Z");

        t3 = ticket("EV-T3", "P1", "REOPENED", null, "2026-11-20T09:00:00Z", hardware, null);
        UUID c3a = cycle(t3, 1, "2026-11-20T09:00:00Z", "2026-11-21T09:00:00Z");
        resolution(c3a, t3, null, "2026-11-21T09:00:00Z", 3600, "RESOLVED_OUTSIDE_SLA", "replaced  CABLE");
        UUID c3b = cycle(t3, 2, "2026-11-25T09:00:00Z", null);
        tracking(c3b, t3, policy, "BREACHED", "2026-12-01T00:00:00Z");

        t4 = ticket("EV-T4", "P3", "NEW", null, "2026-12-01T08:00:00Z", hardware, null);
        UUID c4 = cycle(t4, 1, "2026-12-01T08:00:00Z", null);
        tracking(c4, t4, policy, "CRITICAL", "2026-12-15T18:00:00Z");

        ticket("EV-T5", "P3", "TO_DO", null, "2026-12-02T05:00:00Z", null, null);

        UUID t6 = ticket("EV-T6", "P2", "ARCHIVED", "RESOLVED", "2026-12-03T08:00:00Z", network, null);
        UUID c6 = cycle(t6, 1, "2026-12-03T08:00:00Z", "2026-12-04T08:00:00Z");
        UUID r6a = resolution(c6, t6, null, "2026-12-04T08:00:00Z", 7200, "RESOLVED_WITHIN_SLA", "Swapped port");
        resolution(c6, t6, r6a, "2026-12-04T10:00:00Z", 14400, "RESOLVED_WITHIN_SLA", "Replaced cable");

        UUID t7 = ticket("EV-T7", "P4", "ARCHIVED", "WAITING", "2026-12-05T08:00:00Z", null, null);
        UUID c7 = cycle(t7, 1, "2026-12-05T08:00:00Z", null);
        tracking(c7, t7, policy, "BREACHED", "2026-12-06T08:00:00Z");

        UUID t8 = ticket("EV-T8", "P5", "RESOLVED", null, "2025-06-15T10:00:00Z", hardware, null);
        UUID c8 = cycle(t8, 1, "2025-06-15T10:00:00Z", "2025-06-16T10:00:00Z");
        resolution(c8, t8, null, "2025-06-16T10:00:00Z", 1800, "NOT_CONFIGURED", " Replaced cable ");

        UUID config = scoreConfig();
        snapshot(config, null, "2026-10-01", "2026-11-01", "70.00", "100.00", 86400L, 1, 0);
        snapshot(config, null, "2026-11-01", "2026-12-01", "80.50", "0.00", 3600L, 1, 1);
        snapshot(config, analyst(), "2026-12-01", "2027-01-01", "99.00", "100.00", 60L, 9, 0);
    }

    private UUID category(UUID parent, String name) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO ticket_categories (id, parent_id, name, is_active, sort_order, created_at, created_by,"
                + " updated_at, updated_by, version) VALUES (?, ?, ?, true, 1, ?, 'it', ?, 'it', 0)",
                id, parent, name, ts(NOW), ts(NOW));
        return track("ticket_categories", id);
    }

    private UUID policy() {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO sla_policies (id, priority_id, timing_mode, target_resolution_seconds,"
                + " waiting_pauses_clock, warning_pct, critical_pct, effective_from, is_active, created_at, created_by,"
                + " updated_at, updated_by, version) VALUES (?, ?, 'CALENDAR', 86400, false, 75, 90, ?, false, ?, 'it',"
                + " ?, 'it', 0)", id, UUID.fromString(P1_ID), ts(NOW), ts(NOW), ts(NOW));
        return track("sla_policies", id);
    }

    private UUID ticket(String reference, String priority, String status, String beforeArchive, String receivedAt,
            UUID category, UUID subcategory) {
        UUID id = UUID.randomUUID();
        Timestamp archivedAt = "ARCHIVED".equals(status) ? ts(NOW) : null;
        jdbc.update("INSERT INTO tickets (id, easyvista_reference, subject, category_id, subcategory_id, priority_code,"
                + " status, received_at, archived_at, status_before_archive, created_at, created_by, updated_at,"
                + " updated_by, version) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'it', ?, 'it', 0)",
                id, reference, "Subject " + reference, category, subcategory, priority, status,
                ts(Instant.parse(receivedAt)), archivedAt, beforeArchive, ts(NOW), ts(NOW));
        return track("tickets", id);
    }

    private UUID cycle(UUID ticket, int number, String openedAt, String closedAt) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO ticket_resolution_cycles (id, ticket_id, cycle_number, opened_at, closed_at,"
                + " reopen_reason, created_at, created_by, updated_at, updated_by, version)"
                + " VALUES (?, ?, ?, ?, ?, ?, ?, 'it', ?, 'it', 0)",
                id, ticket, number, ts(Instant.parse(openedAt)), closedAt == null ? null : ts(Instant.parse(closedAt)),
                number == 1 ? null : "Problem came back", ts(NOW), ts(NOW));
        return track("ticket_resolution_cycles", id);
    }

    private UUID resolution(UUID cycle, UUID ticket, UUID supersedes, String resolvedAt, long seconds,
            String outcome, String summary) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO ticket_resolutions (id, cycle_id, ticket_id, supersedes_id, resolved_at, resolved_by,"
                + " summary, calendar_seconds, sla_outcome, created_at, created_by)"
                + " VALUES (?, ?, ?, ?, ?, 'it', ?, ?, ?, ?, 'it')",
                id, cycle, ticket, supersedes, ts(Instant.parse(resolvedAt)), summary, seconds, outcome, ts(NOW));
        return track("ticket_resolutions", id);
    }

    private void tracking(UUID cycle, UUID ticket, UUID policy, String state, String deadline) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO sla_tracking (id, cycle_id, ticket_id, policy_id, cycle_started_at, deadline_at,"
                + " consumed_seconds, waiting_seconds, sla_state, created_at, created_by, updated_at, updated_by,"
                + " version) VALUES (?, ?, ?, ?, ?, ?, 0, 0, ?, ?, 'it', ?, 'it', 0)",
                id, cycle, ticket, policy, ts(NOW), ts(Instant.parse(deadline)), state, ts(NOW), ts(NOW));
        track("sla_tracking", id);
    }

    private UUID scoreConfig() {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO performance_score_config (id, config_version, sla_weight, resolution_weight,"
                + " quality_weight, effectiveness_weight, workload_weight, p1_weight, p2_weight, p3_weight, p4_weight,"
                + " p5_weight, effective_from, is_active, created_at, created_by)"
                + " VALUES (?, 1, 0.3, 0.2, 0.2, 0.2, 0.1, 5, 4, 3, 2, 1, ?, false, ?, 'it')", id, ts(NOW), ts(NOW));
        return track("performance_score_config", id);
    }

    private UUID analyst() {
        UUID user = createUser(Role.ANALYST, "UTC", false).getId();
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO analysts (id, app_user_id, full_name, is_active, created_at, created_by, updated_at,"
                + " updated_by, version) VALUES (?, ?, 'Fixture Analyst', true, ?, 'it', ?, 'it', 0)",
                id, user, ts(NOW), ts(NOW));
        return track("analysts", id);
    }

    private void snapshot(UUID config, UUID analyst, String start, String end, String score, String compliance,
            Long averageSeconds, int resolved, int reopened) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO performance_snapshots (id, analyst_id, score_config_id, period_type, period_start,"
                + " period_end, resolved_count, reopened_count, breached_count, sla_compliance_pct,"
                + " avg_resolution_seconds, sla_component, resolution_component, quality_component,"
                + " effectiveness_component, workload_component, overall_score, computed_at, created_at, created_by)"
                + " VALUES (?, ?, ?, 'MONTH', ?, ?, ?, ?, 0, ?, ?, 50, 50, 50, 50, 50, ?, ?, ?, 'it')",
                id, analyst, config, LocalDate.parse(start), LocalDate.parse(end), resolved, reopened,
                new java.math.BigDecimal(compliance), averageSeconds, new java.math.BigDecimal(score), ts(NOW),
                ts(NOW));
        track("performance_snapshots", id);
    }

    private UUID track(String table, UUID id) {
        created.add(new String[] {table, id.toString()});
        return id;
    }

    // ---------------------------------------------------------------- users and tokens

    private AppUser createUser(Role role, String zone, boolean passwordChangeRequired) {
        String username = role.name().toLowerCase() + "-" + UUID.randomUUID().toString().substring(0, 8);
        String password = TokenHashing.newRawToken();
        AppUser user = users.save(AppUser.create(UUID.randomUUID(), username, passwordEncoder.encode(password),
                "Dashboard " + role.name(), role, zone, passwordChangeRequired));
        track("app_users", user.getId());
        passwords.put(username, password);
        return user;
    }

    private final Map<String, String> passwords = new java.util.HashMap<>();

    private String token(Role role, String zone) throws Exception {
        return loginToken(role, zone, false);
    }

    /** Signs in through the real endpoint, as the SPA does. */
    private String loginToken(Role role, String zone, boolean passwordChangeRequired) throws Exception {
        AppUser user = createUser(role, zone, passwordChangeRequired);
        String body = objectMapper.writeValueAsString(
                Map.of("username", user.getUsername(), "password", passwords.get(user.getUsername())));
        String response = mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).get("accessToken").asText();
    }

    private ResultActions dashboard(String token, String query) throws Exception {
        return mockMvc.perform(get(DASHBOARD + query).header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
    }

    private static Timestamp ts(Instant instant) {
        return Timestamp.from(instant);
    }
}
