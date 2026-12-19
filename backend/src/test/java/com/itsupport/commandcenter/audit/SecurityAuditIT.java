package com.itsupport.commandcenter.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.itsupport.commandcenter.identity.domain.AppUser;
import com.itsupport.commandcenter.identity.domain.AppUserRepository;
import com.itsupport.commandcenter.identity.domain.Role;
import com.itsupport.commandcenter.identity.domain.TokenHashing;
import com.itsupport.commandcenter.support.PostgresTestDatabase;
import jakarta.servlet.http.Cookie;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterEach;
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
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * TASK-013 on the full application (HTTP → identity → event → audit → PostgreSQL). Rows are read
 * back with plain JDBC, independent of the audit entity mapping. Passwords are generated per run.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SecurityAuditIT {

    private static final String AUTH = "/api/v1/auth";
    private static final String ORIGIN = "https://spa.test.invalid";
    private static final String REFRESH_COOKIE = "pitscc_refresh";
    private static final Pattern REFRESH_COOKIE_VALUE = Pattern.compile(REFRESH_COOKIE + "=([^;]*)");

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

    private final List<UUID> createdUsers = new ArrayList<>();

    /** Removes the accounts made here (audit rows stay: they have no foreign key, by design). */
    @AfterEach
    void removeCreatedAccounts() {
        for (UUID id : createdUsers) {
            jdbc.update("UPDATE auth_refresh_tokens SET replaced_by_id = NULL WHERE app_user_id = ?", id);
            jdbc.update("DELETE FROM auth_refresh_tokens WHERE app_user_id = ?", id);
            jdbc.update("DELETE FROM auth_revoked_access_tokens WHERE app_user_id = ?", id);
            jdbc.update("DELETE FROM app_users WHERE id = ?", id);
        }
        createdUsers.clear();
    }

    // ---------------------------------------------------------------- AC-1

    @Test
    void successfulLoginIsAudited() throws Exception {
        Account account = account(false);

        mockMvc.perform(login(account.username(), account.password())).andExpect(status().isOk());

        List<Map<String, Object>> rows = rowsOf(account.id());
        assertThat(rows).hasSize(1);
        Map<String, Object> row = rows.get(0);
        assertThat(row.get("action")).isEqualTo("AUTH_LOGIN_SUCCEEDED");
        assertThat(row.get("outcome")).isEqualTo("SUCCESS");
        assertThat(row.get("actor_name")).isEqualTo(account.username());
        assertThat(row.get("entity_type")).isEqualTo("APP_USER");
        assertThat(row.get("entity_id")).isEqualTo(account.id());
        assertThat(row.get("ip_address")).isEqualTo("127.0.0.1");
        assertThat(row.get("occurred_at")).isNotNull();
        assertThat(row.get("created_by")).isEqualTo("system");
        assertThat(row.get("summary")).isEqualTo("Signed in with username and password.");
    }

    @Test
    void failedLoginsAreAuditedForKnownAndUnknownUsers() throws Exception {
        Account account = account(false);
        String wrong = TokenHashing.newRawToken();

        mockMvc.perform(login(account.username(), wrong)).andExpect(status().isUnauthorized());

        List<Map<String, Object>> rows = rowsOf(account.id());
        assertThat(rows).extracting(row -> row.get("action")).containsExactly("AUTH_LOGIN_FAILED");
        assertThat(rows.get(0).get("outcome")).isEqualTo("FAILURE");
        assertThat(rows.get(0).get("ip_address")).isEqualTo("127.0.0.1");

        String unknown = "ghost-" + UUID.randomUUID();
        mockMvc.perform(login(unknown, wrong)).andExpect(status().isUnauthorized());
        List<Map<String, Object>> unknownRows = jdbc.queryForList(
                "SELECT * FROM audit_logs WHERE actor_name = ?", unknown);
        assertThat(unknownRows).hasSize(1);
        assertThat(unknownRows.get(0).get("action")).isEqualTo("AUTH_LOGIN_FAILED");
        assertThat(unknownRows.get(0).get("outcome")).isEqualTo("FAILURE");
        assertThat(unknownRows.get(0).get("actor_id")).isNull();
        assertThat(unknownRows.get(0).get("entity_id")).isNull();
    }

    @Test
    void lockoutAndEveryOtherAuthEventIsAudited() throws Exception {
        Account account = account(true);
        String wrong = TokenHashing.newRawToken();

        // Forced password change, refresh, refresh-token reuse, logout.
        MvcResult login = mockMvc.perform(login(account.username(), account.password()))
                .andExpect(status().isOk()).andReturn();
        String newPassword = TokenHashing.newRawToken();
        MvcResult changed = mockMvc.perform(post(AUTH + "/password")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken(login))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("currentPassword", account.password(), "newPassword", newPassword))))
                .andExpect(status().isOk()).andReturn();
        MvcResult refreshed = mockMvc.perform(cookieCall(AUTH + "/refresh", refreshCookie(changed)))
                .andExpect(status().isOk()).andReturn();
        mockMvc.perform(cookieCall(AUTH + "/refresh", refreshCookie(changed))).andExpect(status().isUnauthorized());
        mockMvc.perform(cookieCall(AUTH + "/logout", refreshCookie(refreshed))).andExpect(status().isNoContent());

        // Five failures lock the account.
        for (int attempt = 1; attempt <= 5; attempt++) {
            mockMvc.perform(login(account.username(), wrong)).andExpect(status().isUnauthorized());
        }

        assertThat(rowsOf(account.id())).extracting(row -> row.get("action") + "/" + row.get("outcome"))
                .containsExactly(
                        "AUTH_LOGIN_SUCCEEDED/SUCCESS",
                        "AUTH_PASSWORD_CHANGED/SUCCESS",
                        "AUTH_TOKEN_REFRESHED/SUCCESS",
                        "AUTH_REFRESH_TOKEN_REUSE_DETECTED/FAILURE",
                        "AUTH_LOGGED_OUT/SUCCESS",
                        "AUTH_LOGIN_FAILED/FAILURE",
                        "AUTH_LOGIN_FAILED/FAILURE",
                        "AUTH_LOGIN_FAILED/FAILURE",
                        "AUTH_LOGIN_FAILED/FAILURE",
                        "AUTH_LOGIN_FAILED/FAILURE",
                        "AUTH_ACCOUNT_LOCKED/FAILURE");
        // The password change ran in an authenticated request: attributed to the user.
        assertThat(jdbc.queryForObject(
                "SELECT created_by FROM audit_logs WHERE actor_id = ? AND action = 'AUTH_PASSWORD_CHANGED'",
                String.class, account.id())).isEqualTo(account.id().toString());
    }

    // ---------------------------------------------------------------- AC-2

    @Test
    void noPasswordOrTokenEverReachesTheAuditLog() throws Exception {
        Account account = account(true);
        String wrong = TokenHashing.newRawToken();
        mockMvc.perform(login(account.username(), wrong)).andExpect(status().isUnauthorized());
        MvcResult login = mockMvc.perform(login(account.username(), account.password()))
                .andExpect(status().isOk()).andReturn();
        String access = accessToken(login);
        String newPassword = TokenHashing.newRawToken();
        MvcResult changed = mockMvc.perform(post(AUTH + "/password")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + access)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("currentPassword", account.password(), "newPassword", newPassword))))
                .andExpect(status().isOk()).andReturn();
        String refresh = refreshCookie(changed);
        MvcResult refreshed = mockMvc.perform(cookieCall(AUTH + "/refresh", refresh)).andReturn();
        mockMvc.perform(cookieCall(AUTH + "/logout", refreshCookie(refreshed))
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken(refreshed)))
                .andExpect(status().isNoContent());

        List<String> secrets = List.of(account.password(), wrong, newPassword, access, refresh,
                refreshCookie(refreshed), accessToken(changed), accessToken(refreshed),
                TokenHashing.sha256Hex(refresh));
        List<Map<String, Object>> rows = rowsOf(account.id());
        assertThat(rows).hasSizeGreaterThanOrEqualTo(5);
        for (Map<String, Object> row : rows) {
            String everyColumn = row.values().toString();
            for (String secret : secrets) {
                assertThat(everyColumn).doesNotContain(secret);
            }
            assertThat(everyColumn.toLowerCase()).doesNotContain("bearer ").doesNotContain("eyj");
        }
    }

    @Test
    void forgedLineBreaksInTheUsernameAreRemovedAndTheInputNeverReachesTheSummary() throws Exception {
        String typo = "line1\r\nline2-" + UUID.randomUUID();
        mockMvc.perform(login(typo, TokenHashing.newRawToken())).andExpect(status().isUnauthorized());

        String cleaned = typo.replace("\r", "").replace("\n", "").toLowerCase();
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT * FROM audit_logs WHERE actor_name = ?", cleaned);
        assertThat(rows).hasSize(1);
        assertThat((String) rows.get(0).get("summary")).doesNotContain("line1").doesNotContain("line2");
    }

    // ---------------------------------------------------------------- helpers

    private record Account(UUID id, String username, String password) {
    }

    private Account account(boolean passwordChangeRequired) {
        String username = "audit-" + UUID.randomUUID().toString().substring(0, 8);
        String password = TokenHashing.newRawToken();
        AppUser user = AppUser.create(UUID.randomUUID(), username, passwordEncoder.encode(password), "Audit Test",
                Role.ANALYST, "UTC", passwordChangeRequired);
        users.save(user);
        createdUsers.add(user.getId());
        return new Account(user.getId(), username, password);
    }

    private List<Map<String, Object>> rowsOf(UUID actorId) {
        return jdbc.queryForList("SELECT * FROM audit_logs WHERE actor_id = ? ORDER BY occurred_at, id", actorId);
    }

    private MockHttpServletRequestBuilder login(String username, String password) throws Exception {
        return post(AUTH + "/login").contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("username", username, "password", password)));
    }

    private static MockHttpServletRequestBuilder cookieCall(String path, String refreshCookie) {
        return post(path)
                .header(HttpHeaders.ORIGIN, ORIGIN)
                .header("X-Requested-With", "pitscc")
                .cookie(new Cookie(REFRESH_COOKIE, refreshCookie));
    }

    private String accessToken(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("accessToken").asText();
    }

    private static String refreshCookie(MvcResult result) {
        String header = result.getResponse().getHeader(HttpHeaders.SET_COOKIE);
        assertThat(header).isNotNull();
        Matcher matcher = REFRESH_COOKIE_VALUE.matcher(header);
        assertThat(matcher.find()).isTrue();
        return matcher.group(1);
    }

    private String json(Map<String, String> body) throws Exception {
        return objectMapper.writeValueAsString(body);
    }
}
