package com.itsupport.commandcenter.ticket.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.itsupport.commandcenter.identity.domain.AppUser;
import com.itsupport.commandcenter.identity.domain.AppUserRepository;
import com.itsupport.commandcenter.identity.domain.Role;
import com.itsupport.commandcenter.identity.domain.TokenHashing;
import com.itsupport.commandcenter.support.PostgresTestDatabase;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * TASK-021: the ticket REST API on the full application, the real filter chain and a PostgreSQL
 * Testcontainer. References and subjects carry a per-test suffix, so list assertions only see the
 * test's own tickets.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TicketApiIT {

    private static final String TICKETS = "/api/v1/tickets";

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

    /** Rows created by the current test, as (table, id), removed in reverse order afterwards. */
    private final List<String[]> created = new ArrayList<>();

    private String suffix;
    private String analyst;

    @BeforeEach
    void signIn() throws Exception {
        suffix = UUID.randomUUID().toString().substring(0, 8);
        analyst = token(Role.ANALYST);
    }

    @AfterEach
    void removeRows() {
        for (int i = created.size() - 1; i >= 0; i--) {
            String[] row = created.get(i);
            UUID id = UUID.fromString(row[1]);
            switch (row[0]) {
                case "app_users" -> {
                    jdbc.update("DELETE FROM favorites WHERE app_user_id = ?", id);
                    jdbc.update("UPDATE auth_refresh_tokens SET replaced_by_id = NULL WHERE app_user_id = ?", id);
                    jdbc.update("DELETE FROM auth_refresh_tokens WHERE app_user_id = ?", id);
                    jdbc.update("DELETE FROM auth_revoked_access_tokens WHERE app_user_id = ?", id);
                }
                case "tickets" -> {
                    jdbc.update("DELETE FROM favorites WHERE ticket_id = ?", id);
                    jdbc.update("DELETE FROM ticket_comments WHERE ticket_id = ?", id);
                    jdbc.update("DELETE FROM ticket_tags WHERE ticket_id = ?", id);
                    jdbc.update("DELETE FROM ticket_time_entries WHERE ticket_id = ?", id);
                    jdbc.update("DELETE FROM sla_tracking WHERE ticket_id = ?", id);
                    jdbc.update("DELETE FROM ticket_resolutions WHERE ticket_id = ?", id);
                    jdbc.update("DELETE FROM ticket_resolution_cycles WHERE ticket_id = ?", id);
                    jdbc.update("DELETE FROM ticket_status_history WHERE ticket_id = ?", id);
                }
                case "tags" -> jdbc.update("DELETE FROM ticket_tags WHERE tag_id = ?", id);
                default -> { }
            }
            jdbc.update("DELETE FROM " + row[0] + " WHERE id = ?", id);
        }
        created.clear();
    }

    // ---------------------------------------------------------------- AC-1: quick and full registration

    @Test
    void shouldRegisterWithTheFourQuickFieldsOnly() throws Exception {
        String body = json(Map.of("easyVistaReference", "EV-" + suffix, "subject", "VPN down " + suffix,
                "priorityCode", "P2", "receivedAt", "2026-12-18T08:30:00Z"));

        ResultActions result = mockMvc.perform(json(post(TICKETS), analyst, body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("NEW"))
                .andExpect(jsonPath("$.priorityCode").value("P2"))
                .andExpect(jsonPath("$.receivedAt").value("2026-12-18T08:30:00Z"))
                .andExpect(jsonPath("$.allowedTargets",
                        contains("TO_DO", "IN_PROGRESS", "WAITING", "RESOLVED", "ARCHIVED")))
                .andExpect(jsonPath("$.tagIds", empty()))
                .andExpect(jsonPath("$.favorite").value(false))
                .andExpect(jsonPath("$.version").value(0));
        String id = track("tickets", read(result).get("id").asText());
        result.andExpect(header().string(HttpHeaders.LOCATION, endsWith(TICKETS + "/" + id)));

        mockMvc.perform(authorized(get(TICKETS + "/" + id), analyst))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.easyVistaReference").value("EV-" + suffix))
                .andExpect(jsonPath("$.description").doesNotExist());
        mockMvc.perform(authorized(get(TICKETS + "/" + id + "/status-history"), analyst))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].previousStatus").doesNotExist())
                .andExpect(jsonPath("$[0].newStatus").value("NEW"));
    }

    @Test
    void shouldRequireEachOfTheFourQuickFields() throws Exception {
        Map<String, Object> complete = Map.of("easyVistaReference", "EV-" + suffix, "subject", "s",
                "priorityCode", "P3", "receivedAt", "2026-12-18T08:30:00Z");
        for (String missing : complete.keySet()) {
            Map<String, Object> body = new LinkedHashMap<>(complete);
            body.remove(missing);
            mockMvc.perform(json(post(TICKETS), analyst, json(body)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[*].field", hasItem(missing)));
        }
        Map<String, Object> badPriority = new LinkedHashMap<>(complete);
        badPriority.put("priorityCode", "P9");
        mockMvc.perform(json(post(TICKETS), analyst, json(badPriority)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field", hasItem("priorityCode")));
        assertThat(count("SELECT COUNT(*) FROM tickets WHERE easyvista_reference = ?", "EV-" + suffix)).isZero();
    }

    @Test
    void shouldRegisterWithAllFieldsAndTagsAndRefuseDuplicatesOrUnknownTags() throws Exception {
        UUID network = category(null, "Network");
        UUID vpn = category(network, "VPN");
        UUID urgent = tag("urgent");
        UUID remote = tag("remote");
        Map<String, Object> body = new LinkedHashMap<>(Map.of("easyVistaReference", "EV-" + suffix,
                "subject", "VPN down", "priorityCode", "P1", "receivedAt", "2026-12-18T08:30:00Z",
                "description", "Users cannot connect", "errorMessage", "TLS handshake failed",
                "requesterName", "Ana", "categoryId", network.toString(), "subcategoryId", vpn.toString()));
        body.put("tagIds", List.of(urgent.toString(), remote.toString(), urgent.toString()));

        JsonNode ticket = read(mockMvc.perform(json(post(TICKETS), analyst, json(body)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.subcategoryId").value(vpn.toString()))
                .andExpect(jsonPath("$.errorMessage").value("TLS handshake failed"))
                .andExpect(jsonPath("$.tagIds", containsInAnyOrder(urgent.toString(), remote.toString()))));
        track("tickets", ticket.get("id").asText());

        mockMvc.perform(json(post(TICKETS), analyst, json(body)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value("urn:itsupport:problem:conflict"));

        body.put("easyVistaReference", "EV2-" + suffix);
        body.put("tagIds", List.of(UUID.randomUUID().toString()));
        mockMvc.perform(json(post(TICKETS), analyst, json(body)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value("One or more tags do not exist."));
        body.put("tagIds", List.of());
        body.put("subcategoryId", category(null, "Hardware").toString());
        mockMvc.perform(json(post(TICKETS), analyst, json(body)))
                .andExpect(status().isUnprocessableEntity());
        assertThat(count("SELECT COUNT(*) FROM tickets WHERE easyvista_reference = ?", "EV2-" + suffix)).isZero();
    }

    // ---------------------------------------------------------------- AC-2: 409 on optimistic lock

    @Test
    void shouldUpdateWithTheVersionReadAndRefuseAStaleOne() throws Exception {
        String id = register("EV-" + suffix);
        UUID urgent = tag("urgent");
        Map<String, Object> update = new LinkedHashMap<>(Map.of("easyVistaReference", "EV-" + suffix + "-B",
                "subject", "VPN down for everyone", "priorityCode", "P1", "receivedAt", "2026-12-18T07:00:00Z",
                "requesterName", "Rui", "version", 0));
        update.put("tagIds", List.of(urgent.toString()));

        mockMvc.perform(json(put(TICKETS + "/" + id), analyst, json(update)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.easyVistaReference").value("EV-" + suffix + "-B"))
                .andExpect(jsonPath("$.priorityCode").value("P1"))
                .andExpect(jsonPath("$.requesterName").value("Rui"))
                .andExpect(jsonPath("$.tagIds", contains(urgent.toString())))
                .andExpect(jsonPath("$.status").value("NEW"))
                .andExpect(jsonPath("$.version").value(1));

        update.put("subject", "Stale edit");
        mockMvc.perform(json(put(TICKETS + "/" + id), analyst, json(update)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("The ticket was changed by someone else. Reload it and try again."));
        assertThat(jdbc.queryForObject("SELECT subject FROM tickets WHERE id = ?", String.class, UUID.fromString(id)))
                .isEqualTo("VPN down for everyone");

        mockMvc.perform(json(post(TICKETS + "/" + id + "/status-transitions"), analyst,
                        json(Map.of("target", "TO_DO", "version", 0))))
                .andExpect(status().isConflict());
        mockMvc.perform(json(post(TICKETS + "/" + id + "/archive"), analyst, json(Map.of("version", 0))))
                .andExpect(status().isConflict());
        mockMvc.perform(json(put(TICKETS + "/" + id), analyst, json(Map.of("subject", "x"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field", hasItem("version")));
    }

    @Test
    void shouldMoveAlongTheLifecycleAndRefuseWhatItForbids() throws Exception {
        String id = register("EV-" + suffix);
        String transitions = TICKETS + "/" + id + "/status-transitions";

        mockMvc.perform(json(post(transitions), analyst, json(Map.of("target", "REOPENED", "reason", "x",
                        "version", 0))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("A ticket cannot move from NEW to REOPENED."));
        mockMvc.perform(json(post(transitions), analyst, json(Map.of("target", "DONE", "version", 0))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field", hasItem("target")));

        // Resolving needs a summary (TASK-033).
        mockMvc.perform(json(post(transitions), analyst, json(Map.of("target", "RESOLVED", "note", "Fixed DNS",
                        "version", 0))))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value("A resolution summary (reason) is required to resolve a ticket."));
        mockMvc.perform(json(post(transitions), analyst, json(Map.of("target", "RESOLVED", "reason", "Flushed DNS",
                        "note", "Fixed DNS", "version", 0))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESOLVED"))
                .andExpect(jsonPath("$.allowedTargets", contains("REOPENED", "ARCHIVED")))
                .andExpect(jsonPath("$.resolvedAt").isNotEmpty())
                .andExpect(jsonPath("$.version").value(1));
        mockMvc.perform(json(post(transitions), analyst, json(Map.of("target", "REOPENED", "version", 1))))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value("A reason is required to reopen a ticket."));
        mockMvc.perform(json(post(transitions), analyst, json(Map.of("target", "REOPENED",
                        "reason", "Still failing", "version", 1))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REOPENED"));

        mockMvc.perform(authorized(get(TICKETS + "/" + id + "/status-history"), analyst))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].newStatus", contains("NEW", "RESOLVED", "REOPENED")))
                .andExpect(jsonPath("$[1].note").value("Fixed DNS"))
                .andExpect(jsonPath("$[2].reason").value("Still failing"))
                .andExpect(jsonPath("$[2].previousStatus").value("RESOLVED"));
    }

    // ---------------------------------------------------------------- AC-3: archive instead of delete

    @Test
    void shouldArchiveInsteadOfDeleting() throws Exception {
        String owner = token(Role.OWNER);
        String id = register("EV-" + suffix);

        mockMvc.perform(authorized(delete(TICKETS + "/" + id), owner))
                .andExpect(status().isMethodNotAllowed());
        assertThat(count("SELECT COUNT(*) FROM tickets WHERE id = ?", UUID.fromString(id))).isOne();

        mockMvc.perform(json(post(TICKETS + "/" + id + "/archive"), analyst,
                        json(Map.of("reason", "Duplicate", "version", 0))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ARCHIVED"))
                .andExpect(jsonPath("$.statusBeforeArchive").value("NEW"))
                .andExpect(jsonPath("$.allowedTargets", empty()))
                .andExpect(jsonPath("$.archivedAt").isNotEmpty());

        mockMvc.perform(json(put(TICKETS + "/" + id), analyst, json(Map.of("easyVistaReference", "EV-" + suffix,
                        "subject", "edit", "priorityCode", "P3", "receivedAt", "2026-12-18T08:30:00Z", "version", 1))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("The ticket is archived. Unarchive it before changing it."));
        mockMvc.perform(authorized(get(TICKETS).param("q", suffix), analyst))
                .andExpect(jsonPath("$.content", empty()));
        mockMvc.perform(authorized(get(TICKETS).param("q", suffix).param("includeArchived", "true"), analyst))
                .andExpect(jsonPath("$.content[*].status", contains("ARCHIVED")));

        mockMvc.perform(json(post(TICKETS + "/" + id + "/unarchive"), analyst, json(Map.of("version", 1))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("NEW"))
                .andExpect(jsonPath("$.archivedAt").doesNotExist());
        mockMvc.perform(json(post(TICKETS + "/" + id + "/unarchive"), analyst, json(Map.of("version", 2))))
                .andExpect(status().isConflict());
    }

    // ---------------------------------------------------------------- list

    @Test
    void shouldFilterSortAndPageTheList() throws Exception {
        register("EV-" + suffix + "-1", "P3", "2026-12-10T08:00:00Z");
        register("EV-" + suffix + "-2", "P1", "2026-12-12T08:00:00Z");
        String third = register("EV-" + suffix + "-3", "P1", "2026-12-11T08:00:00Z");
        mockMvc.perform(json(post(TICKETS + "/" + third + "/status-transitions"), analyst,
                json(Map.of("target", "IN_PROGRESS", "version", 0)))).andExpect(status().isOk());

        mockMvc.perform(authorized(get(TICKETS).param("q", suffix.toUpperCase()), analyst))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].easyVistaReference",
                        contains("EV-" + suffix + "-2", "EV-" + suffix + "-3", "EV-" + suffix + "-1")))
                .andExpect(jsonPath("$.totalElements").value(3));
        mockMvc.perform(authorized(get(TICKETS).param("q", suffix).param("priority", "P1")
                        .param("status", "IN_PROGRESS"), analyst))
                .andExpect(jsonPath("$.content[*].easyVistaReference", contains("EV-" + suffix + "-3")));
        mockMvc.perform(authorized(get(TICKETS).param("q", suffix).param("sort", "receivedAt,asc")
                        .param("size", "2"), analyst))
                .andExpect(jsonPath("$.content[*].easyVistaReference",
                        contains("EV-" + suffix + "-1", "EV-" + suffix + "-3")))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.totalPages").value(2));

        mockMvc.perform(authorized(get(TICKETS).param("sort", "description"), analyst))
                .andExpect(status().isBadRequest());
        mockMvc.perform(authorized(get(TICKETS).param("status", "DONE"), analyst))
                .andExpect(status().isBadRequest());
        mockMvc.perform(authorized(get(TICKETS).param("q", "%"), analyst))
                .andExpect(status().isOk());
    }

    // ---------------------------------------------------------------- comments and favorites

    @Test
    void shouldLetAnyWriterCommentAndOnlyTheAuthorEdit() throws Exception {
        String id = register("EV-" + suffix);
        String comments = TICKETS + "/" + id + "/comments";

        JsonNode comment = read(mockMvc.perform(json(post(comments), analyst, json(Map.of("body", " Called user "))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.body").value("Called user"))
                .andExpect(jsonPath("$.version").value(0)));
        String commentUrl = comments + "/" + comment.get("id").asText();

        mockMvc.perform(json(put(commentUrl), analyst, json(Map.of("body", "Called user twice", "version", 0))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.body").value("Called user twice"))
                .andExpect(jsonPath("$.version").value(1));
        mockMvc.perform(json(put(commentUrl), analyst, json(Map.of("body", "stale", "version", 0))))
                .andExpect(status().isConflict());
        mockMvc.perform(json(put(commentUrl), token(Role.OWNER), json(Map.of("body", "not mine", "version", 1))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.detail").value("Only the author can change a comment."));
        mockMvc.perform(json(post(comments), analyst, json(Map.of("body", "  "))))
                .andExpect(status().isBadRequest());
        mockMvc.perform(json(post(comments), token(Role.VIEWER), json(Map.of("body", "viewer"))))
                .andExpect(status().isForbidden());

        mockMvc.perform(authorized(get(comments), token(Role.VIEWER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].body", contains("Called user twice")));
        mockMvc.perform(authorized(get(TICKETS + "/" + UUID.randomUUID() + "/comments"), analyst))
                .andExpect(status().isNotFound());
    }

    @Test
    void shouldKeepFavoritesPerUser() throws Exception {
        String id = register("EV-" + suffix);
        String other = token(Role.OWNER);

        mockMvc.perform(authorized(put(TICKETS + "/" + id + "/favorite"), analyst)).andExpect(status().isNoContent());
        mockMvc.perform(authorized(put(TICKETS + "/" + id + "/favorite"), analyst)).andExpect(status().isNoContent());
        assertThat(count("SELECT COUNT(*) FROM favorites WHERE ticket_id = ?", UUID.fromString(id))).isOne();

        mockMvc.perform(authorized(get(TICKETS + "/" + id), analyst)).andExpect(jsonPath("$.favorite").value(true));
        mockMvc.perform(authorized(get(TICKETS + "/" + id), other)).andExpect(jsonPath("$.favorite").value(false));
        mockMvc.perform(authorized(get(TICKETS).param("favorites", "true").param("q", suffix), analyst))
                .andExpect(jsonPath("$.content[*].favorite", contains(true)));
        mockMvc.perform(authorized(get(TICKETS).param("favorites", "true").param("q", suffix), other))
                .andExpect(jsonPath("$.content", empty()));

        mockMvc.perform(authorized(delete(TICKETS + "/" + id + "/favorite"), analyst))
                .andExpect(status().isNoContent());
        mockMvc.perform(authorized(get(TICKETS + "/" + id), analyst)).andExpect(jsonPath("$.favorite").value(false));
        mockMvc.perform(authorized(put(TICKETS + "/" + UUID.randomUUID() + "/favorite"), analyst))
                .andExpect(status().isNotFound());
        mockMvc.perform(authorized(put(TICKETS + "/" + id + "/favorite"), token(Role.VIEWER)))
                .andExpect(status().isForbidden());
    }

    // ---------------------------------------------------------------- AC-4: security matrix

    @Test
    void shouldRequireASignInAndKeepViewersReadOnly() throws Exception {
        String id = register("EV-" + suffix);
        String viewer = token(Role.VIEWER);
        String quick = json(Map.of("easyVistaReference", "EVV-" + suffix, "subject", "s", "priorityCode", "P3",
                "receivedAt", "2026-12-18T08:30:00Z"));

        mockMvc.perform(get(TICKETS)).andExpect(status().isUnauthorized());
        mockMvc.perform(get(TICKETS + "/" + id)).andExpect(status().isUnauthorized());
        mockMvc.perform(post(TICKETS).contentType(MediaType.APPLICATION_JSON).content(quick))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(authorized(get(TICKETS).param("q", suffix), viewer)).andExpect(status().isOk());
        mockMvc.perform(authorized(get(TICKETS + "/" + id), viewer)).andExpect(status().isOk());
        mockMvc.perform(authorized(get(TICKETS + "/" + id + "/status-history"), viewer)).andExpect(status().isOk());
        mockMvc.perform(json(post(TICKETS), viewer, quick)).andExpect(status().isForbidden());
        mockMvc.perform(json(put(TICKETS + "/" + id), viewer, quick)).andExpect(status().isForbidden());
        mockMvc.perform(json(post(TICKETS + "/" + id + "/status-transitions"), viewer,
                json(Map.of("target", "TO_DO", "version", 0)))).andExpect(status().isForbidden());
        mockMvc.perform(json(post(TICKETS + "/" + id + "/archive"), viewer, json(Map.of("version", 0))))
                .andExpect(status().isForbidden());
        mockMvc.perform(authorized(get(TICKETS + "/" + id), viewer)).andExpect(jsonPath("$.version").value(0));

        String owner = token(Role.OWNER);
        mockMvc.perform(json(post(TICKETS + "/" + id + "/status-transitions"), owner,
                json(Map.of("target", "TO_DO", "version", 0)))).andExpect(status().isOk());
        mockMvc.perform(authorized(get(TICKETS + "/" + UUID.randomUUID()), viewer)).andExpect(status().isNotFound());
    }

    // ---------------------------------------------------------------- helpers

    private String register(String reference) throws Exception {
        return register(reference, "P3", "2026-12-18T08:30:00Z");
    }

    private String register(String reference, String priority, String receivedAt) throws Exception {
        String body = json(Map.of("easyVistaReference", reference, "subject", "Subject " + reference,
                "priorityCode", priority, "receivedAt", receivedAt));
        JsonNode node = read(mockMvc.perform(json(post(TICKETS), analyst, body)).andExpect(status().isCreated()));
        return track("tickets", node.get("id").asText());
    }

    private UUID category(UUID parentId, String name) {
        UUID id = UUID.randomUUID();
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("INSERT INTO ticket_categories (id, parent_id, name, is_active, sort_order, created_at,"
                + " created_by, updated_at, updated_by, version) VALUES (?, ?, ?, TRUE, 1, ?, 'test', ?, 'test', 0)",
                id, parentId, name + "-" + suffix, now, now);
        track("ticket_categories", id.toString());
        return id;
    }

    private UUID tag(String name) {
        UUID id = UUID.randomUUID();
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("INSERT INTO tags (id, name, created_at, created_by, updated_at, updated_by, version)"
                + " VALUES (?, ?, ?, 'test', ?, 'test', 0)", id, name + "-" + suffix, now, now);
        track("tags", id.toString());
        return id;
    }

    private long count(String sql, Object arg) {
        return jdbc.queryForObject(sql, Long.class, arg);
    }

    private String track(String table, String id) {
        created.add(new String[] {table, id});
        return id;
    }

    private String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }

    private JsonNode read(ResultActions result) throws Exception {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsString());
    }

    private MockHttpServletRequestBuilder authorized(MockHttpServletRequestBuilder request, String token) {
        return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
    }

    private MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String token, String body) {
        return authorized(request, token).contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private String token(Role role) throws Exception {
        String username = role.name().toLowerCase() + "-" + UUID.randomUUID().toString().substring(0, 8);
        String password = TokenHashing.newRawToken();
        AppUser user = users.save(AppUser.create(UUID.randomUUID(), username, passwordEncoder.encode(password),
                "Ticket " + role.name(), role, "UTC", false));
        track("app_users", user.getId().toString());
        String body = json(Map.of("username", username, "password", password));
        ResultActions login = mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(body)).andExpect(status().isOk());
        return read(login).get("accessToken").asText();
    }
}
