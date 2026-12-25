package com.itsupport.commandcenter.search.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.itsupport.commandcenter.identity.domain.AppUser;
import com.itsupport.commandcenter.identity.domain.AppUserRepository;
import com.itsupport.commandcenter.identity.domain.Role;
import com.itsupport.commandcenter.identity.domain.TokenHashing;
import com.itsupport.commandcenter.support.PostgresTestDatabase;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * TASK-039: {@code GET /api/v1/search}, and TASK-041: {@code GET /api/v1/tickets/{id}/similar}, on
 * the full application, the real filter chain and a PostgreSQL Testcontainer. The search itself is covered on both vendors by {@code SearchPostgresIT}
 * and {@code SearchOracleIT}.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SearchApiIT {

    private static final String SEARCH = "/api/v1/search";
    private static final Instant RECEIVED = Instant.now().minus(2, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);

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

    private final List<UUID> userIds = new ArrayList<>();
    private String word;
    private String viewer;
    private String older;
    private String newer;
    private String article;

    @BeforeEach
    void setUp() throws Exception {
        word = "zq" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        String analyst = signIn(Role.ANALYST);
        viewer = signIn(Role.VIEWER);
        older = register(analyst, "Printer " + word, "P1", RECEIVED);
        newer = register(analyst, "Alarm " + word, "P2", RECEIVED.plusSeconds(60));
        article = id(send(post("/api/v1/knowledge-articles"), analyst, Map.of("title", "Manual", "solution",
                "Restart " + word)));
    }

    @AfterEach
    void cleanUp() {
        jdbc.update("DELETE FROM knowledge_articles WHERE id = ?", UUID.fromString(article));
        for (String ticket : List.of(older, newer)) {
            UUID id = UUID.fromString(ticket);
            jdbc.update("DELETE FROM ticket_resolutions WHERE ticket_id = ?", id);
            jdbc.update("DELETE FROM sla_tracking WHERE ticket_id = ?", id);
            jdbc.update("DELETE FROM ticket_time_entries WHERE ticket_id = ?", id);
            jdbc.update("DELETE FROM ticket_resolution_cycles WHERE ticket_id = ?", id);
            jdbc.update("DELETE FROM ticket_status_history WHERE ticket_id = ?", id);
            jdbc.update("DELETE FROM tickets WHERE id = ?", id);
        }
        for (UUID id : userIds) {
            jdbc.update("DELETE FROM auth_refresh_tokens WHERE app_user_id = ?", id);
            jdbc.update("DELETE FROM app_users WHERE id = ?", id);
        }
    }

    @Test
    void shouldSearchEverySourceForAnySignedInRole() throws Exception {
        search("q", word).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.content[*].id", containsInAnyOrder(older, newer, article)));
        search("q", word, "source", "ARTICLE").andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].source").value("ARTICLE"))
                .andExpect(jsonPath("$.content[0].title").value("Manual"))
                .andExpect(jsonPath("$.content[0].excerpt").value("Restart " + word))
                .andExpect(jsonPath("$.content[0].articleStatus").value("DRAFT"))
                .andExpect(jsonPath("$.content[0].ticket").value(nullValue()));
        search("q", "printer " + word).andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].source").value("TICKET"))
                .andExpect(jsonPath("$.content[0].excerpt").value(nullValue()))
                .andExpect(jsonPath("$.content[0].occurredAt").value(RECEIVED.toString()))
                .andExpect(jsonPath("$.content[0].articleStatus").value(nullValue()))
                .andExpect(jsonPath("$.content[0].ticket.id").value(older))
                .andExpect(jsonPath("$.content[0].ticket.subject").value("Printer " + word))
                .andExpect(jsonPath("$.content[0].ticket.status").value("NEW"))
                .andExpect(jsonPath("$.content[0].ticket.priorityCode").value("P1"));
        mockMvc.perform(get(SEARCH).param("q", word)).andExpect(status().isUnauthorized());
    }

    @Test
    void shouldFilterSortAndPage() throws Exception {
        search("q", word, "priority", "P1", "priority", "P2", "status", "NEW", "sort", "title,asc")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].id", contains(newer, older)));
        search("q", word, "source", "TICKET", "sort", "occurredAt,asc", "size", "1", "page", "1")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].id", contains(newer)))
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.totalPages").value(2));
        search("q", word, "from", RECEIVED.toString(), "to", RECEIVED.plusSeconds(60).toString())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].id", contains(older)));
        search("q", "%").andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
    }

    @ParameterizedTest
    @CsvSource({"sort,priorityCode", "source,COMMENT", "status,OPEN", "priority,P6", "categoryId,x", "from,yesterday",
        "includeArchived,maybe"})
    void shouldRefuseAnInvalidFilterOrSort(String name, String value) throws Exception {
        search("q", word, name, value).andExpect(status().isBadRequest());
    }

    @Test
    void shouldRequireAReasonableText() throws Exception {
        search().andExpect(status().isBadRequest());
        search("q", " ").andExpect(status().isBadRequest());
        search("q", "x".repeat(201)).andExpect(status().isBadRequest());
    }

    // ---------------------------------------------------------------- TASK-041: similar tickets

    @Test
    void shouldReturnSimilarTicketsToAnySignedInRoleWithoutChangingAnything() throws Exception {
        String path = "/api/v1/tickets/" + newer + "/similar";
        similar(path).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
        jdbc.update("""
                INSERT INTO ticket_resolutions (id, cycle_id, ticket_id, resolved_at, resolved_by, summary, solution,
                        calendar_seconds, sla_outcome, created_at, created_by)
                    SELECT gen_random_uuid(), id, ticket_id, now(), 'fixture', 'New cable', 'Order it', 600,
                           'RESOLVED_WITHIN_SLA', now(), 'fixture'
                    FROM ticket_resolution_cycles WHERE ticket_id = ?""", UUID.fromString(older));
        jdbc.update("UPDATE tickets SET status = 'RESOLVED' WHERE id = ?", UUID.fromString(older));
        List<Map<String, Object>> before = stored();

        similar(path).andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].ticketId").value(older))
                .andExpect(jsonPath("$[0].subject").value("Printer " + word))
                .andExpect(jsonPath("$[0].status").value("RESOLVED"))
                .andExpect(jsonPath("$[0].priorityCode").value("P1"))
                .andExpect(jsonPath("$[0].description").value(nullValue()))
                .andExpect(jsonPath("$[0].match.sharedWords", contains(word)))
                .andExpect(jsonPath("$[0].match.sharedCategoryId").value(nullValue()))
                .andExpect(jsonPath("$[0].match.sharedTagIds", hasSize(0)))
                .andExpect(jsonPath("$[0].resolution.summary").value("New cable"))
                .andExpect(jsonPath("$[0].resolution.rootCause").value(nullValue()))
                .andExpect(jsonPath("$[0].resolution.solution").value("Order it"))
                .andExpect(jsonPath("$[0].resolution.calendarSeconds").value(600))
                .andExpect(jsonPath("$[0].resolution.slaOutcome").value("RESOLVED_WITHIN_SLA"))
                .andExpect(jsonPath("$[0].articles", hasSize(0)));

        assertThat(stored()).isEqualTo(before);
        mockMvc.perform(get(path)).andExpect(status().isUnauthorized());
    }

    @Test
    void shouldRefuseAnUnknownTicketOrAnInvalidLimit() throws Exception {
        similar("/api/v1/tickets/" + UUID.randomUUID() + "/similar").andExpect(status().isNotFound());
        similar("/api/v1/tickets/x/similar").andExpect(status().isBadRequest());
        for (String limit : List.of("0", "11", "many")) {
            similar("/api/v1/tickets/" + newer + "/similar?limit=" + limit).andExpect(status().isBadRequest());
        }
    }

    private ResultActions similar(String path) throws Exception {
        return mockMvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, "Bearer " + viewer));
    }

    /** The two tickets as stored, and how many rows each table a side effect could reach holds. */
    private List<Map<String, Object>> stored() {
        List<Map<String, Object>> rows = new ArrayList<>(jdbc.queryForList(
                "SELECT CAST(t.* AS text) AS stored FROM tickets t WHERE id IN (?, ?) ORDER BY id",
                UUID.fromString(older), UUID.fromString(newer)));
        for (String table : List.of("tickets", "ticket_resolutions", "ticket_resolution_cycles",
                "ticket_status_history", "ticket_time_entries", "ticket_comments", "ticket_investigations",
                "sla_tracking", "knowledge_articles", "audit_logs")) {
            rows.add(jdbc.queryForMap("SELECT '" + table + "' AS name, COUNT(*) AS stored FROM " + table));
        }
        return rows;
    }

    // ---------------------------------------------------------------- helpers

    private ResultActions search(String... namesAndValues) throws Exception {
        MockHttpServletRequestBuilder request = get(SEARCH).header(HttpHeaders.AUTHORIZATION, "Bearer " + viewer);
        for (int i = 0; i < namesAndValues.length; i += 2) {
            request.param(namesAndValues[i], namesAndValues[i + 1]);
        }
        return mockMvc.perform(request);
    }

    private String register(String token, String subject, String priority, Instant receivedAt) throws Exception {
        return id(send(post("/api/v1/tickets"), token, Map.of("easyVistaReference", "EV-S-" + UUID.randomUUID()
                .toString().substring(0, 8), "subject", subject, "priorityCode", priority, "receivedAt",
                receivedAt.toString())));
    }

    private ResultActions send(MockHttpServletRequestBuilder request, String token, Map<String, ?> body)
            throws Exception {
        return mockMvc.perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isCreated());
    }

    private JsonNode read(ResultActions result) throws Exception {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsString());
    }

    private String id(ResultActions result) throws Exception {
        return read(result).get("id").asText();
    }

    private String signIn(Role role) throws Exception {
        String username = role.name().toLowerCase() + "-" + word;
        String password = TokenHashing.newRawToken();
        AppUser user = users.save(AppUser.create(UUID.randomUUID(), username, passwordEncoder.encode(password),
                "Search " + role.name(), role, "UTC", false));
        userIds.add(user.getId());
        return read(mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("username", username, "password", password))))
                .andExpect(status().isOk())).get("accessToken").asText();
    }
}
