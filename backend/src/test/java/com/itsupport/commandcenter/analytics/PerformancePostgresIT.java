package com.itsupport.commandcenter.analytics;

import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.itsupport.commandcenter.identity.domain.Role;
import com.itsupport.commandcenter.identity.infrastructure.JwtAccessTokenIssuer;
import com.itsupport.commandcenter.support.PostgresTestDatabase;
import com.jayway.jsonpath.JsonPath;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Performance figures, score, snapshots and their API on PostgreSQL, the primary database. */
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PerformancePostgresIT extends AbstractPerformanceIT {

    private static final String PERFORMANCE = "/api/v1/analytics/performance";
    private static final String TRENDS = "/api/v1/analytics/trends";
    private static final String SNAPSHOTS = "/api/v1/analytics/snapshots";
    private static final String WEIGHTS = "/api/v1/analytics/score-weights";

    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private MockMvc mockMvc;

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        PostgresTestDatabase.registerDataSource(registry);
    }

    /** The container is shared with every other integration test of the run. */
    @AfterEach
    void cleanUp() {
        for (UUID id : ticketIds) {
            jdbc.update("DELETE FROM ticket_resolutions WHERE ticket_id = ?", id);
            jdbc.update("DELETE FROM sla_tracking WHERE ticket_id = ?", id);
            jdbc.update("DELETE FROM ticket_time_entries WHERE ticket_id = ?", id);
            jdbc.update("DELETE FROM ticket_resolution_cycles WHERE ticket_id = ?", id);
            jdbc.update("DELETE FROM ticket_status_history WHERE ticket_id = ?", id);
            jdbc.update("DELETE FROM tickets WHERE id = ?", id);
        }
        policyIds.forEach(id -> jdbc.update("DELETE FROM sla_policies WHERE id = ?", id));
        configIds.forEach(id -> {
            jdbc.update("DELETE FROM performance_snapshots WHERE score_config_id = ?", id);
            jdbc.update("DELETE FROM performance_score_config WHERE id = ?", id);
        });
        jdbc.update("DELETE FROM ticket_categories WHERE id = ?", categoryId);
        jdbc.update("DELETE FROM analysts WHERE id = ?", analystId);
        userIds.forEach(id -> jdbc.update("DELETE FROM app_users WHERE id = ?", id));
    }

    // ---------------------------------------------------------------- TASK-043: API

    @Test
    void shouldPublishScoreWeightsForTheOwnerOnly() throws Exception {
        UUID analyst = newUser(Role.ANALYST);

        send(put(WEIGHTS), analyst, "ANALYST", weights("0.3", "0.1")).andExpect(status().isForbidden());
        send(put(WEIGHTS), userId, "OWNER", weights("0.3", "0.2")).andExpect(status().isUnprocessableEntity());
        send(put(WEIGHTS), userId, "OWNER", weights("1.3", "0.1")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("slaWeight"));
        send(put(WEIGHTS), userId, "OWNER", "{}").andExpect(status().isBadRequest());

        String published = send(put(WEIGHTS), userId, "OWNER", weights("0.3", "0.1")).andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true))
                .andReturn().getResponse().getContentAsString();
        UUID id = UUID.fromString(JsonPath.read(published, "$.id"));
        configIds.add(id);
        send(get(WEIGHTS), analyst, "ANALYST", null).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(id.toString()))
                .andExpect(jsonPath("$[0].slaWeight").value(0.3));
    }

    @Test
    void shouldServePerformanceToTheOwnerAndToTheAnalystConcerned() throws Exception {
        policy("P3", 3600);
        publish("0.3", "0.2", "0.2", "0.2", "0.1");
        seedMonths();
        UUID other = newUser(Role.ANALYST);
        String november = PERFORMANCE + "?from=2026-11-01&to=2026-11-30";

        send(get(november + "&priority=P3&resolutionStatus=RESOLVED&categoryId=" + categoryId), userId, "OWNER", null)
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(jsonPath("$.resolution.resolutions").value(1))
                .andExpect(jsonPath("$.score.overall").value(60.0))
                .andExpect(jsonPath("$.score.breakdown[0].component").value("SLA"));

        // Without a profile an analyst sees nothing, not everyone.
        send(get(november), other, "ANALYST", null).andExpect(status().isForbidden());
        jdbc.update("UPDATE analysts SET app_user_id = ? WHERE id = ?", other, analystId);
        send(get(november), other, "ANALYST", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.resolution.resolutions").value(1));
        send(get(november + "&analystId=" + UUID.randomUUID()), other, "ANALYST", null)
                .andExpect(status().isForbidden());
        send(get(november), newUser(Role.VIEWER), "VIEWER", null).andExpect(status().isForbidden());
        mockMvc.perform(get(november).with(anonymous())).andExpect(status().isUnauthorized());

        send(get(PERFORMANCE + "?priority=P9"), userId, "OWNER", null).andExpect(status().isBadRequest());
        send(get(PERFORMANCE + "?resolutionStatus=MAYBE"), userId, "OWNER", null).andExpect(status().isBadRequest());
        send(get(PERFORMANCE + "?from=2026-11-02&to=2026-11-01"), userId, "OWNER", null)
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void shouldAddSnapshotsOnDemandAndServeTheirTrend() throws Exception {
        policy("P3", 3600);
        publish("0.3", "0.2", "0.2", "0.2", "0.1");
        seedMonths();
        UUID other = newUser(Role.ANALYST);
        jdbc.update("UPDATE analysts SET app_user_id = ? WHERE id = ?", other, analystId);

        send(post(SNAPSHOTS), other, "ANALYST", null).andExpect(status().isForbidden());
        send(post(SNAPSHOTS), userId, "OWNER", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.created").value(greaterThan(0)))
                .andExpect(jsonPath("$.failed").value(0));

        send(get(TRENDS), other, "ANALYST", null).andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(jsonPath("$.period").value("MONTH"))
                .andExpect(jsonPath("$.analystId").value(analystId.toString()))
                .andExpect(jsonPath("$.directions.overallScore").value("FALLING"))
                .andExpect(jsonPath("$.points", hasSize(2)))
                .andExpect(jsonPath("$.points[0].components.workload").value(nullValue()))
                .andExpect(jsonPath("$.points[1].overallScore").value(60.0));
        send(get(TRENDS + "?period=WEEK&analystId=" + analystId), userId, "OWNER", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.points", hasSize(2)));
        send(get(TRENDS), newUser(Role.VIEWER), "VIEWER", null).andExpect(status().isForbidden());
        send(get(TRENDS + "?period=DAY"), userId, "OWNER", null).andExpect(status().isBadRequest());
        send(get(TRENDS + "?from=2026-12-01&to=2026-10-01"), userId, "OWNER", null)
                .andExpect(status().isUnprocessableEntity());
    }

    private ResultActions send(MockHttpServletRequestBuilder request, UUID user, String role, String body)
            throws Exception {
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        return mockMvc.perform(request.with(jwt()
                .jwt(token -> token.subject(user.toString())
                        .claim(JwtAccessTokenIssuer.CLAIM_PWD_CHANGE_REQUIRED, false))
                .authorities(new SimpleGrantedAuthority("ROLE_" + role))));
    }

    /** Adds up to 1 with 0.3 and 0.1. */
    private static String weights(String sla, String workload) {
        return """
                {"slaWeight": %s, "resolutionWeight": 0.2, "qualityWeight": 0.2, "effectivenessWeight": 0.2,
                 "workloadWeight": %s, "p1Weight": 5, "p2Weight": 4, "p3Weight": 3, "p4Weight": 2, "p5Weight": 1}
                """.formatted(sla, workload);
    }
}
