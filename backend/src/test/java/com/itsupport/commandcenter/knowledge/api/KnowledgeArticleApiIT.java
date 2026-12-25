package com.itsupport.commandcenter.knowledge.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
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
import com.itsupport.commandcenter.knowledge.application.KnowledgeArticlePublished;
import com.itsupport.commandcenter.support.PostgresTestDatabase;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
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
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * TASK-037: the knowledge article endpoints on the full application, the real filter chain and a
 * PostgreSQL Testcontainer. The search itself is covered on both vendors by {@code KnowledgePostgresIT}
 * and {@code KnowledgeOracleIT}.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@RecordApplicationEvents
class KnowledgeArticleApiIT {

    private static final String ARTICLES = "/api/v1/knowledge-articles";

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
    private ApplicationEvents events;

    private final List<UUID> userIds = new ArrayList<>();
    private final List<String> tickets = new ArrayList<>();
    private String suffix;
    private String analyst;
    private String viewer;
    private String category;
    private String tag;

    @BeforeEach
    void setUp() throws Exception {
        suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        String owner = signIn(Role.OWNER);
        analyst = signIn(Role.ANALYST);
        viewer = signIn(Role.VIEWER);
        category = id(send(post("/api/v1/categories"), owner, Map.of("name", "KB " + suffix, "sortOrder", 1))
                .andExpect(status().isCreated()));
        tag = id(send(post("/api/v1/tags"), owner, Map.of("name", "kb-" + suffix)).andExpect(status().isCreated()));
    }

    @AfterEach
    void cleanUp() {
        List<UUID> articles = jdbc.queryForList("SELECT a.id FROM knowledge_articles a JOIN app_users u"
                + " ON a.created_by = CAST(u.id AS varchar) WHERE u.username LIKE ?", UUID.class, "%-" + suffix);
        for (UUID id : articles) {
            jdbc.update("DELETE FROM knowledge_article_tags WHERE article_id = ?", id);
            jdbc.update("DELETE FROM knowledge_article_tickets WHERE article_id = ?", id);
            jdbc.update("DELETE FROM knowledge_articles WHERE id = ?", id);
        }
        for (String ticket : tickets) {
            UUID id = UUID.fromString(ticket);
            jdbc.update("DELETE FROM ticket_resolutions WHERE ticket_id = ?", id);
            jdbc.update("DELETE FROM sla_tracking WHERE ticket_id = ?", id);
            jdbc.update("DELETE FROM ticket_time_entries WHERE ticket_id = ?", id);
            jdbc.update("DELETE FROM ticket_investigations WHERE ticket_id = ?", id);
            jdbc.update("DELETE FROM ticket_resolution_cycles WHERE ticket_id = ?", id);
            jdbc.update("DELETE FROM ticket_status_history WHERE ticket_id = ?", id);
            jdbc.update("DELETE FROM ticket_tags WHERE ticket_id = ?", id);
            jdbc.update("DELETE FROM tickets WHERE id = ?", id);
        }
        jdbc.update("DELETE FROM tags WHERE name = ?", "kb-" + suffix);
        jdbc.update("DELETE FROM ticket_categories WHERE name = ?", "KB " + suffix);
        for (UUID id : userIds) {
            jdbc.update("UPDATE auth_refresh_tokens SET replaced_by_id = NULL WHERE app_user_id = ?", id);
            jdbc.update("DELETE FROM auth_refresh_tokens WHERE app_user_id = ?", id);
            jdbc.update("DELETE FROM auth_revoked_access_tokens WHERE app_user_id = ?", id);
            jdbc.update("DELETE FROM app_users WHERE id = ?", id);
        }
    }

    @Test
    void shouldCreateReadUpdateAndListAnArticle() throws Exception {
        String ticket = register("Printer offline");
        ResultActions created = send(post(ARTICLES), analyst, Map.ofEntries(
                Map.entry("title", "Printer " + suffix), Map.entry("summary", "Queue stuck"),
                Map.entry("problem", "Nothing prints"), Map.entry("symptoms", "Jobs pile up"),
                Map.entry("rootCause", "Spooler hung"), Map.entry("technicalEnvironment", "Windows 11"),
                Map.entry("troubleshootingSteps", "Checked the cable"), Map.entry("solution", "Restart the spooler"),
                Map.entry("workaround", "Use the other printer"), Map.entry("categoryId", category),
                Map.entry("tagIds", List.of(tag, tag)), Map.entry("relatedTicketIds", List.of(ticket))))
                .andExpect(status().isCreated());
        String article = id(created);
        assertThat(created.andReturn().getResponse().getHeader(HttpHeaders.LOCATION))
                .endsWith(ARTICLES + "/" + article);

        mockMvc.perform(as(get(ARTICLES + "/" + article), viewer)).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.publishedAt").value(nullValue()))
                .andExpect(jsonPath("$.sourceTicketId").value(nullValue()))
                .andExpect(jsonPath("$.problem").value("Nothing prints"))
                .andExpect(jsonPath("$.symptoms").value("Jobs pile up"))
                .andExpect(jsonPath("$.rootCause").value("Spooler hung"))
                .andExpect(jsonPath("$.technicalEnvironment").value("Windows 11"))
                .andExpect(jsonPath("$.troubleshootingSteps").value("Checked the cable"))
                .andExpect(jsonPath("$.solution").value("Restart the spooler"))
                .andExpect(jsonPath("$.workaround").value("Use the other printer"))
                .andExpect(jsonPath("$.categoryId").value(category))
                .andExpect(jsonPath("$.tagIds", contains(tag)))
                .andExpect(jsonPath("$.relatedTickets", hasSize(1)))
                .andExpect(jsonPath("$.relatedTickets[0].id").value(ticket))
                .andExpect(jsonPath("$.relatedTickets[0].subject").value("Printer offline"))
                .andExpect(jsonPath("$.version").value(0));

        // A full replacement: what the body leaves out is cleared.
        send(put(ARTICLES + "/" + article), analyst, Map.of("title", "Plotter " + suffix, "version", 0))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Plotter " + suffix))
                .andExpect(jsonPath("$.solution").value(nullValue()))
                .andExpect(jsonPath("$.tagIds", hasSize(0)))
                .andExpect(jsonPath("$.relatedTickets", hasSize(0)))
                .andExpect(jsonPath("$.version").value(1));
        send(put(ARTICLES + "/" + article), analyst, Map.of("title", "Stale", "version", 0))
                .andExpect(status().isConflict());

        mockMvc.perform(as(get(ARTICLES).param("q", suffix).param("sort", "title,asc"), viewer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(article))
                .andExpect(jsonPath("$.content[0].title").value("Plotter " + suffix));
    }

    @Test
    void shouldPublishArchiveAndRestore() throws Exception {
        String article = id(send(post(ARTICLES), analyst, Map.of("title", "VPN " + suffix))
                .andExpect(status().isCreated()));
        String path = ARTICLES + "/" + article;

        String publishedAt = read(send(post(path + "/publish"), analyst, Map.of("version", 0))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PUBLISHED")))
                .get("publishedAt").asText();
        assertThat(events.stream(KnowledgeArticlePublished.class)).singleElement()
                .satisfies(event -> {
                    assertThat(event.articleId()).hasToString(article);
                    assertThat(event.at()).isEqualTo(Instant.parse(publishedAt));
                });
        send(post(path + "/publish"), analyst, Map.of("version", 1)).andExpect(status().isConflict());
        send(post(path + "/archive"), analyst, Map.of("version", 0)).andExpect(status().isConflict());
        send(post(path + "/archive"), analyst, Map.of("version", 1)).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ARCHIVED"));

        // Frozen and out of the default list while archived.
        send(put(path), analyst, Map.of("title", "Other", "version", 2)).andExpect(status().isConflict());
        mockMvc.perform(as(get(ARTICLES).param("q", suffix), viewer))
                .andExpect(jsonPath("$.totalElements").value(0));
        mockMvc.perform(as(get(ARTICLES).param("q", suffix).param("status", "ARCHIVED"), viewer))
                .andExpect(jsonPath("$.totalElements").value(1));

        send(post(path + "/unarchive"), analyst, Map.of("version", 2)).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PUBLISHED"))
                .andExpect(jsonPath("$.publishedAt").value(publishedAt));
        mockMvc.perform(as(delete(path), analyst)).andExpect(status().isMethodNotAllowed());
    }

    @Test
    void shouldCreateFromAResolvedTicketWithTheResolutionInForce() throws Exception {
        String ticket = register("VPN drops");
        String path = "/api/v1/tickets/" + ticket + "/knowledge-articles";
        send(post(path), analyst, Map.of()).andExpect(status().isConflict());

        send(post("/api/v1/tickets/" + ticket + "/investigations"), analyst, Map.of("title", "Look",
                "symptoms", "Drops hourly", "rootCause", "Maybe the router")).andExpect(status().isCreated());
        send(post("/api/v1/tickets/" + ticket + "/status-transitions"), analyst, resolve(ticket))
                .andExpect(status().isOk());

        // Only a summary so far: the cause comes from the investigation, the solution is the summary.
        send(post(path), analyst, Map.of()).andExpect(status().isCreated())
                .andExpect(jsonPath("$.rootCause").value("Maybe the router"))
                .andExpect(jsonPath("$.solution").value("Fixed the VPN"));

        UUID resolution = jdbc.queryForObject("SELECT id FROM ticket_resolutions WHERE ticket_id = ?", UUID.class,
                UUID.fromString(ticket));
        send(post("/api/v1/resolutions/" + resolution + "/corrections"), analyst, Map.of("summary", "Fixed the VPN",
                "rootCause", "Expired certificate", "solution", "Renewed the certificate"))
                .andExpect(status().isCreated());

        ResultActions created = send(post(path), analyst, Map.of()).andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("VPN drops"))
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.summary").value("Fixed the VPN"))
                .andExpect(jsonPath("$.symptoms").value("Drops hourly"))
                .andExpect(jsonPath("$.rootCause").value("Expired certificate"))
                .andExpect(jsonPath("$.solution").value("Renewed the certificate"))
                .andExpect(jsonPath("$.categoryId").value(category))
                .andExpect(jsonPath("$.tagIds", contains(tag)))
                .andExpect(jsonPath("$.sourceTicketId").value(ticket));
        String article = id(created);
        assertThat(created.andReturn().getResponse().getHeader(HttpHeaders.LOCATION))
                .endsWith(ARTICLES + "/" + article);

        // The source ticket stays related even when an update leaves it out.
        send(put(ARTICLES + "/" + article), analyst, Map.of("title", "VPN", "version", 0)).andExpect(status().isOk())
                .andExpect(jsonPath("$.sourceTicketId").value(ticket))
                .andExpect(jsonPath("$.relatedTickets[*].id", contains(ticket)));

        // Reopened: not resolved now.
        send(post("/api/v1/tickets/" + ticket + "/reopenings"), analyst, Map.of("reason", "Back", "version",
                version(ticket))).andExpect(status().isCreated());
        send(post(path), analyst, Map.of()).andExpect(status().isConflict());
        send(post("/api/v1/tickets/" + UUID.randomUUID() + "/knowledge-articles"), analyst, Map.of())
                .andExpect(status().isNotFound());
    }

    @Test
    void shouldLetOnlyWritersWrite() throws Exception {
        String article = id(send(post(ARTICLES), analyst, Map.of("title", "VPN " + suffix)));
        Map<String, Object> version = Map.of("version", 0);

        send(post(ARTICLES), viewer, Map.of("title", "x")).andExpect(status().isForbidden());
        send(put(ARTICLES + "/" + article), viewer, Map.of("title", "x", "version", 0))
                .andExpect(status().isForbidden());
        send(post(ARTICLES + "/" + article + "/publish"), viewer, version).andExpect(status().isForbidden());
        send(post(ARTICLES + "/" + article + "/archive"), viewer, version).andExpect(status().isForbidden());
        send(post(ARTICLES + "/" + article + "/unarchive"), viewer, version).andExpect(status().isForbidden());
        send(post("/api/v1/tickets/" + UUID.randomUUID() + "/knowledge-articles"), viewer, Map.of())
                .andExpect(status().isForbidden());
        mockMvc.perform(get(ARTICLES)).andExpect(status().isUnauthorized());
        mockMvc.perform(get(ARTICLES + "/" + article)).andExpect(status().isUnauthorized());
    }

    @Test
    void shouldRefuseInvalidInput() throws Exception {
        send(post(ARTICLES), analyst, Map.of("title", " ")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("title"));
        send(post(ARTICLES), analyst, Map.of("title", "x", "solution", "x".repeat(20_001)))
                .andExpect(status().isBadRequest());
        send(post(ARTICLES), analyst, Map.of("title", "x", "categoryId", UUID.randomUUID()))
                .andExpect(status().isUnprocessableEntity());
        send(post(ARTICLES), analyst, Map.of("title", "x", "tagIds", List.of(UUID.randomUUID())))
                .andExpect(status().isUnprocessableEntity());
        send(post(ARTICLES), analyst, Map.of("title", "x", "relatedTicketIds", List.of(UUID.randomUUID())))
                .andExpect(status().isUnprocessableEntity());
        send(put(ARTICLES + "/" + UUID.randomUUID()), analyst, Map.of("title", "x", "version", 0))
                .andExpect(status().isNotFound());

        mockMvc.perform(as(get(ARTICLES + "/" + UUID.randomUUID()), viewer)).andExpect(status().isNotFound());
        mockMvc.perform(as(get(ARTICLES).param("sort", "solution"), viewer)).andExpect(status().isBadRequest());
        mockMvc.perform(as(get(ARTICLES).param("status", "OPEN"), viewer)).andExpect(status().isBadRequest());
        mockMvc.perform(as(get(ARTICLES).param("q", "x".repeat(201)), viewer)).andExpect(status().isBadRequest());
    }

    // ---------------------------------------------------------------- helpers

    private String register(String subject) throws Exception {
        Map<String, Object> body = new HashMap<>(Map.of("easyVistaReference", "EV-KA-" + UUID.randomUUID().toString()
                .substring(0, 8), "subject", subject, "priorityCode", "P5", "receivedAt",
                Instant.now().minusSeconds(600).toString(), "categoryId", category, "tagIds", List.of(tag)));
        String ticket = id(send(post("/api/v1/tickets"), analyst, body).andExpect(status().isCreated()));
        tickets.add(ticket);
        return ticket;
    }

    private Map<String, Object> resolve(String ticket) throws Exception {
        return Map.of("target", "RESOLVED", "version", version(ticket), "reason", "Fixed the VPN");
    }

    private long version(String ticket) throws Exception {
        return read(mockMvc.perform(as(get("/api/v1/tickets/" + ticket), analyst))).get("version").asLong();
    }

    private ResultActions send(MockHttpServletRequestBuilder request, String token, Map<String, ?> body)
            throws Exception {
        return mockMvc.perform(as(request, token).contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body)));
    }

    private static MockHttpServletRequestBuilder as(MockHttpServletRequestBuilder request, String token) {
        return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
    }

    private JsonNode read(ResultActions result) throws Exception {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsString());
    }

    private String id(ResultActions result) throws Exception {
        return read(result).get("id").asText();
    }

    private String signIn(Role role) throws Exception {
        String username = role.name().toLowerCase() + "-" + suffix;
        String password = TokenHashing.newRawToken();
        AppUser user = users.save(AppUser.create(UUID.randomUUID(), username, passwordEncoder.encode(password),
                "Knowledge " + role.name(), role, "UTC", false));
        userIds.add(user.getId());
        return read(mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("username", username, "password", password))))
                .andExpect(status().isOk())).get("accessToken").asText();
    }
}
