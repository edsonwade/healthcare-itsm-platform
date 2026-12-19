package com.itsupport.commandcenter.catalog.api;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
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
import java.util.HashMap;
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
 * TASK-019: catalog endpoints on the full application, the real filter chain and a PostgreSQL
 * Testcontainer. Names carry a per-test suffix so the assertions never depend on other data.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CatalogApiIT {

    private static final String PRIORITIES = "/api/v1/priorities";
    private static final String CATEGORIES = "/api/v1/categories";
    private static final String TAGS = "/api/v1/tags";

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
    private final Map<String, String> passwords = new HashMap<>();

    private String suffix;
    private String owner;

    @BeforeEach
    void signIn() throws Exception {
        suffix = UUID.randomUUID().toString().substring(0, 8);
        owner = token(Role.OWNER, false);
    }

    @AfterEach
    void removeRows() {
        for (int i = created.size() - 1; i >= 0; i--) {
            String[] row = created.get(i);
            UUID id = UUID.fromString(row[1]);
            switch (row[0]) {
                case "app_users" -> {
                    jdbc.update("UPDATE auth_refresh_tokens SET replaced_by_id = NULL WHERE app_user_id = ?", id);
                    jdbc.update("DELETE FROM auth_refresh_tokens WHERE app_user_id = ?", id);
                    jdbc.update("DELETE FROM auth_revoked_access_tokens WHERE app_user_id = ?", id);
                }
                case "tickets" -> jdbc.update("DELETE FROM ticket_tags WHERE ticket_id = ?", id);
                default -> { }
            }
            jdbc.update("DELETE FROM " + row[0] + " WHERE id = ?", id);
        }
        created.clear();
    }

    // ---------------------------------------------------------------- priorities (read-only P1-P5)

    @Test
    void shouldListTheFivePrioritiesInOrderAndReadOneByCode() throws Exception {
        mockMvc.perform(authorized(get(PRIORITIES), token(Role.VIEWER, false)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(5)))
                .andExpect(jsonPath("$[*].code", contains("P1", "P2", "P3", "P4", "P5")))
                .andExpect(jsonPath("$[0].label").value("Critical"))
                .andExpect(jsonPath("$[0].levelName").value("CRITICAL"))
                .andExpect(jsonPath("$[0].colorToken").value("priority-p1"))
                .andExpect(jsonPath("$[4].levelName").value("VERY_LOW"));

        mockMvc.perform(authorized(get(PRIORITIES + "/P3"), owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("P3"))
                .andExpect(jsonPath("$.label").value("Medium"))
                .andExpect(jsonPath("$.sortOrder").value(3));

        mockMvc.perform(authorized(get(PRIORITIES + "/P9"), owner))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].message").value("must be one of P1, P2, P3, P4, P5"));
    }

    @Test
    void shouldOfferNoWayToChangeAPriorityEvenToTheOwner() throws Exception {
        String body = "{\"code\":\"P6\",\"label\":\"Extra\"}";
        mockMvc.perform(json(post(PRIORITIES), owner, body)).andExpect(status().isMethodNotAllowed());
        mockMvc.perform(json(put(PRIORITIES + "/P1"), owner, body)).andExpect(status().isMethodNotAllowed());
        mockMvc.perform(authorized(delete(PRIORITIES + "/P1"), owner)).andExpect(status().isMethodNotAllowed());

        mockMvc.perform(authorized(get(PRIORITIES), owner)).andExpect(jsonPath("$", hasSize(5)));
    }

    // ---------------------------------------------------------------- categories

    @Test
    void shouldCreateACategoryTreeAndReadIt() throws Exception {
        JsonNode network = createCategory(null, "Network " + suffix, "Links and access", 2);
        String networkId = network.get("id").asText();
        assertCreated(network, "Network " + suffix);
        JsonNode vpn = createCategory(networkId, "VPN", null, 1);
        createCategory(networkId, "Wi-Fi", null, 2);
        createCategory(null, "Hardware " + suffix, null, 1);

        mockMvc.perform(authorized(get(CATEGORIES + "/" + networkId), token(Role.VIEWER, false)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Network " + suffix))
                .andExpect(jsonPath("$.description").value("Links and access"))
                .andExpect(jsonPath("$.parentId").value(nullValue()))
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.version").value(0))
                .andExpect(jsonPath("$.subcategories[*].name", contains("VPN", "Wi-Fi")))
                .andExpect(jsonPath("$.subcategories[0].parentId").value(networkId));

        mockMvc.perform(authorized(get(CATEGORIES + "/" + vpn.get("id").asText()), owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.parentId").value(networkId))
                .andExpect(jsonPath("$.subcategories", empty()));

        mockMvc.perform(authorized(get(CATEGORIES), token(Role.ANALYST, false)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.name == 'Network " + suffix + "')].subcategories[*].name",
                        contains("VPN", "Wi-Fi")))
                .andExpect(jsonPath("$[?(@.name == 'Hardware " + suffix + "')].subcategories[*]", empty()))
                // subcategories only appear nested, never at the top level
                .andExpect(jsonPath("$[?(@.name == 'VPN')]", empty()));

        mockMvc.perform(authorized(get(CATEGORIES + "/" + UUID.randomUUID()), owner))
                .andExpect(status().isNotFound());
    }

    @Test
    void shouldRefuseASubcategoryUnderASubcategoryOrAnUnknownParent() throws Exception {
        String networkId = createCategory(null, "Network " + suffix, null, 1).get("id").asText();
        String vpnId = createCategory(networkId, "VPN", null, 1).get("id").asText();

        mockMvc.perform(json(post(CATEGORIES), owner, category(vpnId, "Client", null, 1)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.type").value("urn:itsupport:problem:business-rule-violation"))
                .andExpect(jsonPath("$.detail").value("A subcategory can only be added to a top-level category."));

        mockMvc.perform(json(post(CATEGORIES), owner, category(UUID.randomUUID().toString(), "Orphan", null, 1)))
                .andExpect(status().isNotFound());
    }

    @Test
    void shouldRefuseDuplicateNamesAtTheSameLevelRegardlessOfCase() throws Exception {
        String networkId = createCategory(null, "Network " + suffix, null, 1).get("id").asText();
        String hardwareId = createCategory(null, "Hardware " + suffix, null, 2).get("id").asText();
        createCategory(networkId, "VPN", null, 1);

        mockMvc.perform(json(post(CATEGORIES), owner, category(null, "  NETWORK " + suffix + " ", null, 3)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("A category named 'NETWORK " + suffix + "' already exists."));
        mockMvc.perform(json(post(CATEGORIES), owner, category(networkId, "vpn", null, 2)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("This category already has a subcategory named 'vpn'."));
        // the same name under another category is fine
        createCategory(hardwareId, "VPN", null, 1);
    }

    @Test
    void shouldUpdateACategoryWithTheVersionItWasReadAt() throws Exception {
        String networkId = createCategory(null, "Network " + suffix, null, 1).get("id").asText();
        String vpnId = createCategory(networkId, "VPN", null, 1).get("id").asText();
        createCategory(networkId, "Wi-Fi", null, 2);

        mockMvc.perform(json(put(CATEGORIES + "/" + vpnId), owner, update("Remote access", "Tunnels", 5, false, 0)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Remote access"))
                .andExpect(jsonPath("$.description").value("Tunnels"))
                .andExpect(jsonPath("$.sortOrder").value(5))
                .andExpect(jsonPath("$.active").value(false))
                .andExpect(jsonPath("$.parentId").value(networkId))
                .andExpect(jsonPath("$.version").value(1));

        // stale version
        mockMvc.perform(json(put(CATEGORIES + "/" + vpnId), owner, update("Again", null, 5, true, 0)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail")
                        .value("The category was changed by someone else. Reload it and try again."));
        // renaming onto a sibling's name
        mockMvc.perform(json(put(CATEGORIES + "/" + vpnId), owner, update("wi-fi", null, 5, false, 1)))
                .andExpect(status().isConflict());

        // inactive entries are hidden from the default tree and shown on request
        mockMvc.perform(authorized(get(CATEGORIES), owner))
                .andExpect(jsonPath("$[?(@.name == 'Network " + suffix + "')].subcategories[*].name",
                        contains("Wi-Fi")));
        mockMvc.perform(authorized(get(CATEGORIES + "?includeInactive=true"), owner))
                .andExpect(jsonPath("$[?(@.name == 'Network " + suffix + "')].subcategories[*].name",
                        contains("Wi-Fi", "Remote access")));

        mockMvc.perform(json(put(CATEGORIES + "/" + UUID.randomUUID()), owner, update("X", null, 1, true, 0)))
                .andExpect(status().isNotFound());
    }

    @Test
    void shouldValidateCategoryFields() throws Exception {
        mockMvc.perform(json(post(CATEGORIES), owner, "{\"name\":\" \",\"sortOrder\":-1}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field", contains("name", "sortOrder")));
        mockMvc.perform(json(post(CATEGORIES), owner, category(null, "x".repeat(101), "d".repeat(501), 1)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field", contains("description", "name")));
        String id = createCategory(null, "Network " + suffix, null, 1).get("id").asText();
        mockMvc.perform(json(put(CATEGORIES + "/" + id), owner, "{\"name\":\"Network\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field", contains("active", "sortOrder", "version")));
    }

    @Test
    void shouldDeleteOnlyAnUnusedCategoryWithoutSubcategories() throws Exception {
        String networkId = createCategory(null, "Network " + suffix, null, 1).get("id").asText();
        String vpnId = createCategory(networkId, "VPN", null, 1).get("id").asText();
        String hardwareId = createCategory(null, "Hardware " + suffix, null, 2).get("id").asText();
        ticket(UUID.fromString(hardwareId), null);

        mockMvc.perform(authorized(delete(CATEGORIES + "/" + networkId), owner))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail")
                        .value("The category has subcategories. Delete them first, or deactivate it."));
        mockMvc.perform(authorized(delete(CATEGORIES + "/" + hardwareId), owner))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("The category is used by tickets or articles. Deactivate it instead."));

        mockMvc.perform(authorized(delete(CATEGORIES + "/" + vpnId), owner)).andExpect(status().isNoContent());
        mockMvc.perform(authorized(delete(CATEGORIES + "/" + networkId), owner)).andExpect(status().isNoContent());
        mockMvc.perform(authorized(get(CATEGORIES + "/" + networkId), owner)).andExpect(status().isNotFound());
        mockMvc.perform(authorized(delete(CATEGORIES + "/" + networkId), owner)).andExpect(status().isNotFound());
        // the hardware category is still readable after the refused delete
        mockMvc.perform(authorized(get(CATEGORIES + "/" + hardwareId), owner)).andExpect(status().isOk());
    }

    // ---------------------------------------------------------------- tags

    @Test
    void shouldCreateUpdateListAndDeleteTags() throws Exception {
        JsonNode vpn = createTag("VPN-" + suffix, "tag-blue");
        assertCreated(vpn, "VPN-" + suffix);
        String vpnId = vpn.get("id").asText();
        String printerId = createTag("Printer-" + suffix, null).get("id").asText();

        mockMvc.perform(authorized(get(TAGS + "/" + vpnId), token(Role.VIEWER, false)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("VPN-" + suffix))
                .andExpect(jsonPath("$.colorToken").value("tag-blue"))
                .andExpect(jsonPath("$.version").value(0));
        mockMvc.perform(authorized(get(TAGS), token(Role.ANALYST, false)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.name =~ /.*-" + suffix + "/)].name",
                        contains("Printer-" + suffix, "VPN-" + suffix)));

        mockMvc.perform(json(post(TAGS), owner, tag("vpn-" + suffix.toUpperCase(), null)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("A tag named 'vpn-" + suffix.toUpperCase() + "' already exists."));

        mockMvc.perform(json(put(TAGS + "/" + vpnId), owner, tagUpdate("Remote-" + suffix, "tag-green", 0)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Remote-" + suffix))
                .andExpect(jsonPath("$.colorToken").value("tag-green"))
                .andExpect(jsonPath("$.version").value(1));
        mockMvc.perform(json(put(TAGS + "/" + vpnId), owner, tagUpdate("Stale-" + suffix, null, 0)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("The tag was changed by someone else. Reload it and try again."));
        mockMvc.perform(json(put(TAGS + "/" + vpnId), owner, tagUpdate("PRINTER-" + suffix, null, 1)))
                .andExpect(status().isConflict());

        // a tag on a ticket stays
        UUID ticket = ticket(null, null);
        jdbc.update("INSERT INTO ticket_tags (ticket_id, tag_id, created_at, created_by) VALUES (?, ?, ?, 'it')",
                ticket, UUID.fromString(printerId), Timestamp.from(Instant.now()));
        mockMvc.perform(authorized(delete(TAGS + "/" + printerId), owner))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("The tag is used by tickets or articles. Remove it from them first."));

        mockMvc.perform(authorized(delete(TAGS + "/" + vpnId), owner)).andExpect(status().isNoContent());
        mockMvc.perform(authorized(get(TAGS + "/" + vpnId), owner)).andExpect(status().isNotFound());
    }

    @Test
    void shouldValidateTagFields() throws Exception {
        mockMvc.perform(json(post(TAGS), owner, tag(" ", "Not A Token")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field", contains("colorToken", "name")))
                .andExpect(jsonPath("$.errors[0].message").value("must be a design token name such as tag-blue"));
        mockMvc.perform(json(post(TAGS), owner, tag("x".repeat(51), null)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("name"));
    }

    // ---------------------------------------------------------------- AC-2: owner-only writes

    @Test
    void shouldRequireASignInAndLetEveryRoleRead() throws Exception {
        for (String path : List.of(PRIORITIES, CATEGORIES, TAGS)) {
            mockMvc.perform(get(path)).andExpect(status().isUnauthorized());
            for (Role role : Role.values()) {
                mockMvc.perform(authorized(get(path), token(role, false))).andExpect(status().isOk());
            }
        }
    }

    @Test
    void shouldRefuseEveryCatalogWriteToAnalystAndViewer() throws Exception {
        String categoryId = createCategory(null, "Network " + suffix, null, 1).get("id").asText();
        String tagId = createTag("VPN-" + suffix, null).get("id").asText();

        for (Role role : List.of(Role.ANALYST, Role.VIEWER)) {
            String token = token(role, false);
            List<MockHttpServletRequestBuilder> writes = List.of(
                    json(post(CATEGORIES), token, category(null, "Other " + suffix, null, 1)),
                    json(post(CATEGORIES), token, category(categoryId, "Sub", null, 1)),
                    json(put(CATEGORIES + "/" + categoryId), token, update("Renamed", null, 1, true, 0)),
                    authorized(delete(CATEGORIES + "/" + categoryId), token),
                    json(post(TAGS), token, tag("Other-" + suffix, null)),
                    json(put(TAGS + "/" + tagId), token, tagUpdate("Renamed-" + suffix, null, 0)),
                    authorized(delete(TAGS + "/" + tagId), token));
            for (MockHttpServletRequestBuilder write : writes) {
                mockMvc.perform(write)
                        .andExpect(status().isForbidden())
                        .andExpect(header().string(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_PROBLEM_JSON_VALUE))
                        .andExpect(jsonPath("$.type").value("urn:itsupport:problem:forbidden"))
                        .andExpect(jsonPath("$.detail").value("You are not allowed to do this."));
            }
        }

        // nothing changed
        mockMvc.perform(authorized(get(CATEGORIES + "/" + categoryId), owner))
                .andExpect(jsonPath("$.name").value("Network " + suffix))
                .andExpect(jsonPath("$.version").value(0))
                .andExpect(jsonPath("$.subcategories", empty()));
        mockMvc.perform(authorized(get(TAGS + "/" + tagId), owner))
                .andExpect(jsonPath("$.name").value("VPN-" + suffix));
        Integer others = jdbc.queryForObject("SELECT COUNT(*) FROM ticket_categories WHERE name = ?", Integer.class,
                "Other " + suffix);
        org.assertj.core.api.Assertions.assertThat(others).isZero();
    }

    @Test
    void shouldRefuseCatalogReadsAndWritesWhileThePasswordChangeIsPending() throws Exception {
        String pending = token(Role.OWNER, true);
        mockMvc.perform(authorized(get(CATEGORIES), pending)).andExpect(status().isForbidden());
        mockMvc.perform(json(post(TAGS), pending, tag("Pending-" + suffix, null))).andExpect(status().isForbidden());
    }

    // ---------------------------------------------------------------- helpers

    private JsonNode createCategory(String parentId, String name, String description, int sortOrder)
            throws Exception {
        String response = mockMvc.perform(json(post(CATEGORIES), owner, category(parentId, name, description, sortOrder)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        JsonNode node = objectMapper.readTree(response);
        track("ticket_categories", UUID.fromString(node.get("id").asText()));
        return node;
    }

    private JsonNode createTag(String name, String colorToken) throws Exception {
        String response = mockMvc.perform(json(post(TAGS), owner, tag(name, colorToken)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        JsonNode node = objectMapper.readTree(response);
        track("tags", UUID.fromString(node.get("id").asText()));
        return node;
    }

    private static void assertCreated(JsonNode node, String name) {
        org.assertj.core.api.Assertions.assertThat(node.get("name").asText()).isEqualTo(name);
        org.assertj.core.api.Assertions.assertThat(node.get("version").asLong()).isZero();
        // UUIDv7 from UuidGenerator (ADR-004)
        org.assertj.core.api.Assertions.assertThat(UUID.fromString(node.get("id").asText()).version()).isEqualTo(7);
    }

    private String category(String parentId, String name, String description, int sortOrder) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("parentId", parentId);
        body.put("name", name);
        body.put("description", description);
        body.put("sortOrder", sortOrder);
        return objectMapper.writeValueAsString(body);
    }

    private String update(String name, String description, int sortOrder, boolean active, long version)
            throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", name);
        body.put("description", description);
        body.put("sortOrder", sortOrder);
        body.put("active", active);
        body.put("version", version);
        return objectMapper.writeValueAsString(body);
    }

    private String tag(String name, String colorToken) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", name);
        body.put("colorToken", colorToken);
        return objectMapper.writeValueAsString(body);
    }

    private String tagUpdate(String name, String colorToken, long version) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", name);
        body.put("colorToken", colorToken);
        body.put("version", version);
        return objectMapper.writeValueAsString(body);
    }

    /** A minimal ticket row, to put a category or tag in use (the ticket API does not exist yet). */
    private UUID ticket(UUID categoryId, UUID subcategoryId) {
        UUID id = UUID.randomUUID();
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("INSERT INTO tickets (id, easyvista_reference, subject, category_id, subcategory_id, priority_code,"
                + " status, received_at, created_at, created_by, updated_at, updated_by, version)"
                + " VALUES (?, ?, 'Catalog fixture', ?, ?, 'P3', 'NEW', ?, ?, 'it', ?, 'it', 0)",
                id, "EV-CAT-" + suffix + "-" + created.size(), categoryId, subcategoryId, now, now, now);
        return track("tickets", id);
    }

    private UUID track(String table, UUID id) {
        created.add(new String[] {table, id.toString()});
        return id;
    }

    private MockHttpServletRequestBuilder authorized(MockHttpServletRequestBuilder request, String token) {
        return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
    }

    private MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String token, String body) {
        return authorized(request, token).contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private String token(Role role, boolean passwordChangeRequired) throws Exception {
        String username = role.name().toLowerCase() + "-" + UUID.randomUUID().toString().substring(0, 8);
        String password = TokenHashing.newRawToken();
        AppUser user = users.save(AppUser.create(UUID.randomUUID(), username, passwordEncoder.encode(password),
                "Catalog " + role.name(), role, "UTC", passwordChangeRequired));
        track("app_users", user.getId());
        passwords.put(username, password);
        String body = objectMapper.writeValueAsString(Map.of("username", username, "password", password));
        ResultActions login = mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(body)).andExpect(status().isOk());
        return objectMapper.readTree(login.andReturn().getResponse().getContentAsString()).get("accessToken").asText();
    }
}
