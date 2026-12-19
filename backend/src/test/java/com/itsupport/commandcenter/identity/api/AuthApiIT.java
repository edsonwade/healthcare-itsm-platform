package com.itsupport.commandcenter.identity.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.itsupport.commandcenter.identity.application.AuthProperties;
import com.itsupport.commandcenter.identity.application.TokenPurgeService;
import com.itsupport.commandcenter.identity.domain.AppUser;
import com.itsupport.commandcenter.identity.domain.AppUserRepository;
import com.itsupport.commandcenter.identity.domain.RefreshTokenRepository;
import com.itsupport.commandcenter.identity.domain.Role;
import com.itsupport.commandcenter.identity.domain.TokenHashing;
import com.itsupport.commandcenter.identity.infrastructure.JwtAccessTokenIssuer;
import com.itsupport.commandcenter.support.MutableClock;
import com.itsupport.commandcenter.support.PostgresTestDatabase;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.PlainHeader;
import com.nimbusds.jose.crypto.ECDSASigner;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.jwk.ECKey;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.PlainJWT;
import com.nimbusds.jwt.SignedJWT;
import jakarta.servlet.http.Cookie;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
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
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * Security test suite of TASK-012 on the full application (filter chain, controller, services,
 * PostgreSQL Testcontainer). Passwords and keys are generated per run; time moves only through
 * the {@link MutableClock}.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthApiIT {

    private static final Instant START = Instant.parse("2026-12-19T09:00:00Z");
    private static final String AUTH = "/api/v1/auth";
    private static final String ORIGIN = "https://spa.test.invalid";
    private static final Pattern REFRESH_COOKIE_VALUE = Pattern.compile(AuthController.REFRESH_COOKIE + "=([^;]*)");

    @TestConfiguration(proxyBeanMethods = false)
    static class TestClockConfig {
        @Bean
        @Primary
        MutableClock testClock() {
            return new MutableClock(START);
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
    private RefreshTokenRepository refreshTokens;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private MutableClock clock;
    @Autowired
    private ECKey jwtSigningKey;
    @Autowired
    private AuthProperties properties;
    @Autowired
    private TokenPurgeService purge;

    @Autowired
    private JdbcTemplate jdbc;

    /** Accounts made by the current test; removed afterwards (the database is shared by every IT). */
    private final List<UUID> createdUsers = new ArrayList<>();

    @BeforeEach
    void resetClock() {
        clock.set(START);
    }

    /**
     * Leaves no account behind: other ITs on the same container rely on the user table, e.g. the
     * owner bootstrap only runs while no OWNER exists.
     */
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

    // ---------------------------------------------------------------- sign-in, session, cookie

    @Test
    void loginReturnsTheAccessTokenInTheBodyAndTheRefreshTokenOnlyInAStrictHttpOnlyCookie() throws Exception {
        Account account = account(Role.ANALYST, false);

        MvcResult result = mockMvc.perform(login(account.username(), account.password()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(600))
                .andExpect(jsonPath("$.passwordChangeRequired").value(false))
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").doesNotExist())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andReturn();

        String cookie = result.getResponse().getHeader(HttpHeaders.SET_COOKIE);
        assertThat(cookie).startsWith(AuthController.REFRESH_COOKIE + "=")
                .contains("Path=/api/v1/auth", "HttpOnly", "Secure", "SameSite=Strict", "Max-Age=28800")
                .doesNotContain("Domain=");
        String refresh = refreshCookie(result);
        assertThat(result.getResponse().getContentAsString()).doesNotContain(refresh);
        assertThat(refreshTokens.findByTokenHash(TokenHashing.sha256Hex(refresh))).isPresent();

        SignedJWT jwt = SignedJWT.parse(accessToken(result));
        assertThat(jwt.getHeader().getAlgorithm()).isEqualTo(JWSAlgorithm.ES256);
        assertThat(jwt.getHeader().getType()).isEqualTo(new JOSEObjectType(JwtAccessTokenIssuer.TOKEN_TYPE));
        assertThat(jwt.getHeader().getKeyID()).isEqualTo(jwtSigningKey.getKeyID());
        JWTClaimsSet claims = jwt.getJWTClaimsSet();
        assertThat(claims.getSubject()).isEqualTo(account.id().toString());
        assertThat(claims.getIssuer()).isEqualTo(properties.jwt().issuer());
        assertThat(claims.getAudience()).containsExactly(properties.jwt().audience());
        assertThat(claims.getStringListClaim(JwtAccessTokenIssuer.CLAIM_ROLES)).containsExactly("ANALYST");
        assertThat(claims.getLongClaim(JwtAccessTokenIssuer.CLAIM_TOKEN_VERSION)).isZero();
        assertThat(claims.getBooleanClaim(JwtAccessTokenIssuer.CLAIM_PWD_CHANGE_REQUIRED)).isFalse();
        assertThat(claims.getJWTID()).isNotBlank();
        assertThat(claims.getIssueTime().toInstant()).isEqualTo(START);
        assertThat(claims.getNotBeforeTime().toInstant()).isEqualTo(START);
        assertThat(claims.getExpirationTime().toInstant()).isEqualTo(START.plus(Duration.ofMinutes(10)));
        assertThat(claims.getClaims().keySet()).doesNotContain("username", "name", "email");
    }

    @Test
    void noHttpSessionIsEverCreated() throws Exception {
        Account account = account(Role.OWNER, false);
        MvcResult login = mockMvc.perform(login(account.username(), account.password())).andReturn();
        String token = accessToken(login);

        List<MvcResult> results = List.of(login,
                mockMvc.perform(get(AUTH + "/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token)).andReturn(),
                mockMvc.perform(get(AUTH + "/me")).andReturn(),
                mockMvc.perform(cookieCall(AUTH + "/refresh", refreshCookie(login))).andReturn());
        for (MvcResult result : results) {
            assertThat(result.getRequest().getSession(false)).isNull();
            assertThat(result.getResponse().getHeaders(HttpHeaders.SET_COOKIE))
                    .noneMatch(value -> value.startsWith("JSESSIONID"));
        }
    }

    @Test
    void everyLoginFailureGetsTheSame401() throws Exception {
        Account account = account(Role.ANALYST, false);
        String wrong = TokenHashing.newRawToken();
        for (MockHttpServletRequestBuilder request : List.of(login(account.username(), wrong),
                login("nobody-" + UUID.randomUUID(), wrong))) {
            mockMvc.perform(request)
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.type").value("urn:itsupport:problem:unauthorized"))
                    .andExpect(jsonPath("$.detail").value("Invalid username or password."))
                    .andExpect(jsonPath("$.traceId").isNotEmpty())
                    .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
        }
        mockMvc.perform(post(AUTH + "/login").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void fiveFailedAttemptsLockTheAccountForFifteenMinutes() throws Exception {
        Account account = account(Role.ANALYST, false);
        MvcResult before = mockMvc.perform(login(account.username(), account.password())).andReturn();
        String tokenBeforeLock = accessToken(before);
        String wrong = TokenHashing.newRawToken();

        for (int attempt = 1; attempt <= 5; attempt++) {
            mockMvc.perform(login(account.username(), wrong)).andExpect(status().isUnauthorized());
        }
        AppUser locked = users.findById(account.id()).orElseThrow();
        assertThat(locked.getLockedUntil()).isEqualTo(START.plus(Duration.ofMinutes(15)));

        // The right password does not help while locked, and the answer is the same.
        mockMvc.perform(login(account.username(), account.password()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Invalid username or password."));
        // Tokens issued before the lock stop working (token version incremented).
        mockMvc.perform(get(AUTH + "/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenBeforeLock))
                .andExpect(status().isUnauthorized());

        clock.advance(Duration.ofMinutes(14).plusSeconds(59));
        mockMvc.perform(login(account.username(), account.password())).andExpect(status().isUnauthorized());
        clock.advance(Duration.ofSeconds(1));
        mockMvc.perform(login(account.username(), account.password())).andExpect(status().isOk());
        assertThat(users.findById(account.id()).orElseThrow().getFailedLoginCount()).isZero();
    }

    @Test
    void fourFailuresThenASuccessResetTheCounter() throws Exception {
        Account account = account(Role.ANALYST, false);
        String wrong = TokenHashing.newRawToken();
        for (int attempt = 1; attempt <= 4; attempt++) {
            mockMvc.perform(login(account.username(), wrong)).andExpect(status().isUnauthorized());
        }
        mockMvc.perform(login(account.username(), account.password())).andExpect(status().isOk());
        for (int attempt = 1; attempt <= 4; attempt++) {
            mockMvc.perform(login(account.username(), wrong)).andExpect(status().isUnauthorized());
        }
        mockMvc.perform(login(account.username(), account.password())).andExpect(status().isOk());
    }

    // ---------------------------------------------------------------- 401 / 403 matrix

    @Test
    void anonymousRequestsGet401ExceptLoginAndHealth() throws Exception {
        mockMvc.perform(get("/api/v1/health")).andExpect(status().isOk());
        for (MockHttpServletRequestBuilder request : List.of(get(AUTH + "/me"),
                post(AUTH + "/password").contentType(MediaType.APPLICATION_JSON).content("{}"),
                get("/api/v1/tickets"), post("/api/v1/tickets"), get("/api/docs"))) {
            mockMvc.perform(request)
                    .andExpect(status().isUnauthorized())
                    .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                    .andExpect(jsonPath("$.type").value("urn:itsupport:problem:unauthorized"));
        }
        // Outside /api/** everything is denied.
        mockMvc.perform(get("/actuator/health")).andExpect(status().isUnauthorized());
    }

    @Test
    void roleMatrixViewerReadsOnlyAnalystAndOwnerWrite() throws Exception {
        String viewer = loginToken(account(Role.VIEWER, false));
        String analyst = loginToken(account(Role.ANALYST, false));
        String owner = loginToken(account(Role.OWNER, false));

        // Reads pass security for every role (404: no such resource yet, but authorization passed).
        for (String token : List.of(viewer, analyst, owner)) {
            mockMvc.perform(get("/api/v1/tickets").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                    .andExpect(status().isNotFound());
            mockMvc.perform(get(AUTH + "/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                    .andExpect(status().isOk());
        }
        mockMvc.perform(post("/api/v1/tickets").header(HttpHeaders.AUTHORIZATION, "Bearer " + viewer))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.type").value("urn:itsupport:problem:forbidden"))
                .andExpect(jsonPath("$.detail").value("You are not allowed to do this."));
        for (String token : List.of(analyst, owner)) {
            // 404/405 from MVC (no such endpoint yet): the request got past authorization.
            mockMvc.perform(post("/api/v1/tickets").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                    .andExpect(result -> assertThat(result.getResponse().getStatus()).isIn(404, 405));
        }
        // Outside /api/** even an owner is denied.
        mockMvc.perform(get("/actuator/health").header(HttpHeaders.AUTHORIZATION, "Bearer " + owner))
                .andExpect(status().isForbidden());
    }

    @Test
    void pendingPasswordChangeAllowsOnlyPasswordMeAndLogout() throws Exception {
        Account account = account(Role.OWNER, true);
        MvcResult login = mockMvc.perform(login(account.username(), account.password()))
                .andExpect(jsonPath("$.passwordChangeRequired").value(true))
                .andReturn();
        String token = accessToken(login);
        String bearer = "Bearer " + token;

        mockMvc.perform(get(AUTH + "/me").header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value(account.username()))
                .andExpect(jsonPath("$.role").value("OWNER"))
                .andExpect(jsonPath("$.passwordChangeRequired").value(true))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
        for (MockHttpServletRequestBuilder request : List.of(get("/api/v1/tickets"), post("/api/v1/tickets"))) {
            mockMvc.perform(request.header(HttpHeaders.AUTHORIZATION, bearer))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.detail").value("Change your password before using the application."));
        }

        String newPassword = TokenHashing.newRawToken();
        MvcResult changed = mockMvc.perform(post(AUTH + "/password").header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("currentPassword", account.password(), "newPassword", newPassword))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.passwordChangeRequired").value(false))
                .andReturn();
        String fresh = accessToken(changed);

        mockMvc.perform(get("/api/v1/tickets").header(HttpHeaders.AUTHORIZATION, "Bearer " + fresh))
                .andExpect(status().isNotFound());
        // The token issued before the change (stale tv) and the old refresh family are dead.
        mockMvc.perform(get(AUTH + "/me").header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer error=\"invalid_token\""));
        mockMvc.perform(cookieCall(AUTH + "/refresh", refreshCookie(login))).andExpect(status().isUnauthorized());
        mockMvc.perform(cookieCall(AUTH + "/refresh", refreshCookie(changed))).andExpect(status().isOk());
        mockMvc.perform(login(account.username(), newPassword)).andExpect(status().isOk());
    }

    @Test
    void passwordChangeRejectsAWrongCurrentPassword() throws Exception {
        Account account = account(Role.ANALYST, false);
        String token = loginToken(account);
        mockMvc.perform(post(AUTH + "/password").header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("currentPassword", TokenHashing.newRawToken(),
                                "newPassword", TokenHashing.newRawToken()))))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(get(AUTH + "/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk());
    }

    // ---------------------------------------------------------------- token rejection

    @Test
    void aValidTokenIsAccepted() throws Exception {
        Account account = account(Role.ANALYST, false);
        expectAccepted(sign(account, claims -> { }));
    }

    @Test
    void expiredTokensAreRejectedAfterTheThirtySecondSkew() throws Exception {
        Account account = account(Role.ANALYST, false);
        String token = loginToken(account);
        clock.advance(Duration.ofMinutes(10).plusSeconds(30));
        expectAccepted(token);
        clock.advance(Duration.ofSeconds(1));
        expectRejected(token);
    }

    @Test
    void notYetValidTokensAreRejected() throws Exception {
        Account account = account(Role.ANALYST, false);
        expectRejected(sign(account, claims -> claims.notBeforeTime(Date.from(START.plusSeconds(31)))));
    }

    @Test
    void tamperedTokensAreRejected() throws Exception {
        Account account = account(Role.VIEWER, false);
        String[] parts = loginToken(account).split("\\.");
        JWTClaimsSet original = JWTClaimsSet.parse(new String(Base64.getUrlDecoder().decode(parts[1])));
        JWTClaimsSet elevated = new JWTClaimsSet.Builder(original)
                .claim(JwtAccessTokenIssuer.CLAIM_ROLES, List.of("OWNER")).build();
        String payload = Base64.getUrlEncoder().withoutPadding().encodeToString(elevated.toString().getBytes());
        expectRejected(parts[0] + "." + payload + "." + parts[2]);

        char[] signature = parts[2].toCharArray();
        signature[10] = signature[10] == 'A' ? 'B' : 'A';
        expectRejected(parts[0] + "." + parts[1] + "." + new String(signature));
    }

    @Test
    void algorithmNoneIsRejected() throws Exception {
        Account account = account(Role.OWNER, false);
        PlainHeader header = new PlainHeader.Builder()
                .type(new JOSEObjectType(JwtAccessTokenIssuer.TOKEN_TYPE)).build();
        expectRejected(new PlainJWT(header, claims(account).build()).serialize());
    }

    @Test
    void hmacSignedTokensAreRejected() throws Exception {
        Account account = account(Role.OWNER, false);
        byte[] macKey = new byte[32];
        new SecureRandom().nextBytes(macKey);
        SignedJWT hs256 = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.HS256)
                .type(new JOSEObjectType(JwtAccessTokenIssuer.TOKEN_TYPE))
                .keyID(jwtSigningKey.getKeyID()).build(), claims(account).build());
        hs256.sign(new MACSigner(macKey));
        expectRejected(hs256.serialize());

        // Key confusion: the public key's encoded form used as an HMAC secret.
        SignedJWT confused = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.HS256)
                .type(new JOSEObjectType(JwtAccessTokenIssuer.TOKEN_TYPE)).build(), claims(account).build());
        confused.sign(new MACSigner(jwtSigningKey.toECPublicKey().getEncoded()));
        expectRejected(confused.serialize());
    }

    @Test
    void tokensSignedWithAnotherKeyOrWithoutTheAccessTokenTypeAreRejected() throws Exception {
        Account account = account(Role.OWNER, false);
        ECKey foreign = com.itsupport.commandcenter.config.security.JwtSigningKeys.generateEphemeral();
        SignedJWT other = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.ES256)
                .type(new JOSEObjectType(JwtAccessTokenIssuer.TOKEN_TYPE))
                .keyID(jwtSigningKey.getKeyID()).build(), claims(account).build());
        other.sign(new ECDSASigner(foreign));
        expectRejected(other.serialize());

        SignedJWT plainJwtType = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.ES256).type(JOSEObjectType.JWT)
                .keyID(jwtSigningKey.getKeyID()).build(), claims(account).build());
        plainJwtType.sign(new ECDSASigner(jwtSigningKey));
        expectRejected(plainJwtType.serialize());
    }

    @Test
    void wrongIssuerOrAudienceAndMissingClaimsAreRejected() throws Exception {
        Account account = account(Role.OWNER, false);
        expectRejected(sign(account, claims -> claims.issuer("someone-else")));
        expectRejected(sign(account, claims -> claims.audience("another-api")));
        expectRejected(sign(account, claims -> claims.audience((String) null)));
        expectRejected(sign(account, claims -> claims.jwtID(null)));
        expectRejected(sign(account, claims -> claims.claim(JwtAccessTokenIssuer.CLAIM_TOKEN_VERSION, null)));
        expectRejected(sign(account, claims -> claims.claim(JwtAccessTokenIssuer.CLAIM_ROLES, null)));
        expectRejected(sign(account, claims -> claims.expirationTime(null)));
        expectRejected(sign(account, claims -> claims.subject(UUID.randomUUID().toString())));
        expectRejected(sign(account, claims -> claims.subject("not-a-uuid")));
    }

    @Test
    void staleTokenVersionIsRejected() throws Exception {
        Account account = account(Role.OWNER, false);
        expectAccepted(sign(account, claims -> claims.claim(JwtAccessTokenIssuer.CLAIM_TOKEN_VERSION, 0L)));
        AppUser user = users.findById(account.id()).orElseThrow();
        user.revokeAllTokens();
        users.save(user);
        expectRejected(sign(account, claims -> claims.claim(JwtAccessTokenIssuer.CLAIM_TOKEN_VERSION, 0L)));
        expectAccepted(sign(account, claims -> claims.claim(JwtAccessTokenIssuer.CLAIM_TOKEN_VERSION, 1L)));
    }

    @Test
    void tokensAreNotAcceptedFromTheQueryString() throws Exception {
        String token = loginToken(account(Role.OWNER, false));
        mockMvc.perform(get(AUTH + "/me").param("access_token", token)).andExpect(status().isUnauthorized());
    }

    // ---------------------------------------------------------------- refresh and logout

    @Test
    void refreshRotatesTheCookieAndReuseRevokesTheWholeFamily() throws Exception {
        Account account = account(Role.ANALYST, false);
        MvcResult login = mockMvc.perform(login(account.username(), account.password())).andReturn();
        String first = refreshCookie(login);

        clock.advance(Duration.ofMinutes(5));
        MvcResult rotated = mockMvc.perform(cookieCall(AUTH + "/refresh", first))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andReturn();
        String second = refreshCookie(rotated);
        assertThat(second).isNotEqualTo(first);
        String accessAfterRefresh = accessToken(rotated);
        expectAccepted(accessAfterRefresh);

        // Replay of the rotated token: 401, cookie cleared, family and access tokens revoked.
        MvcResult replay = mockMvc.perform(cookieCall(AUTH + "/refresh", first))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("The session has expired. Sign in again."))
                .andReturn();
        assertThat(replay.getResponse().getHeader(HttpHeaders.SET_COOKIE)).contains("Max-Age=0");
        mockMvc.perform(cookieCall(AUTH + "/refresh", second)).andExpect(status().isUnauthorized());
        expectRejected(accessAfterRefresh);
        assertThat(refreshTokens.findByTokenHash(TokenHashing.sha256Hex(second)).orElseThrow().getRevokedAt())
                .isNotNull();

        // A fresh sign-in starts a new family that works.
        MvcResult again = mockMvc.perform(login(account.username(), account.password())).andReturn();
        mockMvc.perform(cookieCall(AUTH + "/refresh", refreshCookie(again))).andExpect(status().isOk());
    }

    @Test
    void refreshExpiresAfterTheIdleLifetime() throws Exception {
        Account account = account(Role.ANALYST, false);
        String cookie = refreshCookie(mockMvc.perform(login(account.username(), account.password())).andReturn());
        clock.advance(Duration.ofMinutes(30).plusSeconds(1));
        mockMvc.perform(cookieCall(AUTH + "/refresh", cookie)).andExpect(status().isUnauthorized());
    }

    @Test
    void refreshWithoutOrWithAnUnknownCookieIs401() throws Exception {
        mockMvc.perform(cookieCall(AUTH + "/refresh", null)).andExpect(status().isUnauthorized());
        mockMvc.perform(cookieCall(AUTH + "/refresh", TokenHashing.newRawToken())).andExpect(status().isUnauthorized());
    }

    @Test
    void refreshAndLogoutRequireTheOriginAndTheCustomHeader() throws Exception {
        Account account = account(Role.ANALYST, false);
        String cookie = refreshCookie(mockMvc.perform(login(account.username(), account.password())).andReturn());

        for (String path : List.of(AUTH + "/refresh", AUTH + "/logout")) {
            List<MockHttpServletRequestBuilder> refused = List.of(
                    post(path).cookie(new Cookie(AuthController.REFRESH_COOKIE, cookie)),
                    post(path).cookie(new Cookie(AuthController.REFRESH_COOKIE, cookie))
                            .header(AuthController.REQUESTED_WITH_HEADER, AuthController.REQUESTED_WITH_VALUE),
                    post(path).cookie(new Cookie(AuthController.REFRESH_COOKIE, cookie))
                            .header(HttpHeaders.ORIGIN, ORIGIN),
                    post(path).cookie(new Cookie(AuthController.REFRESH_COOKIE, cookie))
                            .header(HttpHeaders.ORIGIN, "https://evil.test.invalid")
                            .header(AuthController.REQUESTED_WITH_HEADER, AuthController.REQUESTED_WITH_VALUE),
                    post(path).cookie(new Cookie(AuthController.REFRESH_COOKIE, cookie))
                            .header(HttpHeaders.ORIGIN, ORIGIN)
                            .header(AuthController.REQUESTED_WITH_HEADER, "XMLHttpRequest"));
            for (MockHttpServletRequestBuilder request : refused) {
                mockMvc.perform(request)
                        .andExpect(status().isForbidden())
                        .andExpect(jsonPath("$.type").value("urn:itsupport:problem:forbidden"))
                        .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
            }
        }
        // Nothing was revoked by the refused calls.
        mockMvc.perform(cookieCall(AUTH + "/refresh", cookie)).andExpect(status().isOk());
    }

    @Test
    void logoutRevokesTheFamilyDenyListsTheAccessTokenAndClearsTheCookie() throws Exception {
        Account account = account(Role.ANALYST, false);
        MvcResult login = mockMvc.perform(login(account.username(), account.password())).andReturn();
        String access = accessToken(login);
        String cookie = refreshCookie(login);
        // A second browser of the same user keeps working: only this token is deny-listed.
        String otherBrowser = loginToken(account);

        MvcResult logout = mockMvc.perform(cookieCall(AUTH + "/logout", cookie)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + access))
                .andExpect(status().isNoContent())
                .andReturn();
        assertThat(logout.getResponse().getHeader(HttpHeaders.SET_COOKIE))
                .startsWith(AuthController.REFRESH_COOKIE + "=;").contains("Max-Age=0", "Path=/api/v1/auth");

        expectRejected(access);
        expectAccepted(otherBrowser);
        mockMvc.perform(cookieCall(AUTH + "/refresh", cookie)).andExpect(status().isUnauthorized());
        // Idempotent, also without any credential.
        mockMvc.perform(cookieCall(AUTH + "/logout", cookie)).andExpect(status().isNoContent());
        mockMvc.perform(cookieCall(AUTH + "/logout", null)).andExpect(status().isNoContent());
    }

    @Test
    void purgeRemovesExpiredDenyListEntriesAndRefreshTokens() throws Exception {
        Account account = account(Role.ANALYST, false);
        MvcResult login = mockMvc.perform(login(account.username(), account.password())).andReturn();
        String cookie = refreshCookie(login);
        mockMvc.perform(cookieCall(AUTH + "/logout", cookie)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken(login))).andExpect(status().isNoContent());

        clock.advance(Duration.ofHours(8).plusSeconds(1));
        TokenPurgeService.PurgeResult result = purge.purgeExpired();

        assertThat(result.revokedAccessTokens()).isPositive();
        assertThat(result.refreshTokens()).isPositive();
        assertThat(refreshTokens.findByTokenHash(TokenHashing.sha256Hex(cookie))).isEmpty();
    }

    // ---------------------------------------------------------------- helpers

    private record Account(UUID id, String username, String password) {
    }

    private Account account(Role role, boolean passwordChangeRequired) {
        String username = role.name().toLowerCase() + "-" + UUID.randomUUID().toString().substring(0, 8);
        String password = TokenHashing.newRawToken();
        AppUser user = AppUser.create(UUID.randomUUID(), username, passwordEncoder.encode(password),
                "Test " + role.name(), role, "UTC", passwordChangeRequired);
        users.save(user);
        createdUsers.add(user.getId());
        return new Account(user.getId(), username, password);
    }

    private MockHttpServletRequestBuilder login(String username, String password) throws Exception {
        return post(AUTH + "/login").contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("username", username, "password", password)));
    }

    private String loginToken(Account account) throws Exception {
        MvcResult result = mockMvc.perform(login(account.username(), account.password()))
                .andExpect(status().isOk()).andReturn();
        return accessToken(result);
    }

    private static MockHttpServletRequestBuilder cookieCall(String path, String refreshCookie) {
        MockHttpServletRequestBuilder request = post(path)
                .header(HttpHeaders.ORIGIN, ORIGIN)
                .header(AuthController.REQUESTED_WITH_HEADER, AuthController.REQUESTED_WITH_VALUE);
        return refreshCookie == null ? request : request.cookie(new Cookie(AuthController.REFRESH_COOKIE, refreshCookie));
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

    /** Claims as the server issues them, for the clock's current time. */
    private JWTClaimsSet.Builder claims(Account account) {
        Instant now = clock.instant();
        return new JWTClaimsSet.Builder()
                .issuer(properties.jwt().issuer())
                .audience(properties.jwt().audience())
                .subject(account.id().toString())
                .jwtID(UUID.randomUUID().toString())
                .issueTime(Date.from(now))
                .notBeforeTime(Date.from(now))
                .expirationTime(Date.from(now.plus(Duration.ofMinutes(10))))
                .claim(JwtAccessTokenIssuer.CLAIM_ROLES, List.of("OWNER"))
                .claim(JwtAccessTokenIssuer.CLAIM_TOKEN_VERSION, 0L)
                .claim(JwtAccessTokenIssuer.CLAIM_PWD_CHANGE_REQUIRED, false);
    }

    /** Signed with the application's real key, so only the changed claim can make it fail. */
    private String sign(Account account, Consumer<JWTClaimsSet.Builder> change) throws Exception {
        JWTClaimsSet.Builder builder = claims(account);
        change.accept(builder);
        SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.ES256)
                .type(new JOSEObjectType(JwtAccessTokenIssuer.TOKEN_TYPE))
                .keyID(jwtSigningKey.getKeyID()).build(), builder.build());
        jwt.sign(new ECDSASigner(jwtSigningKey));
        return jwt.serialize();
    }

    private void expectAccepted(String token) throws Exception {
        mockMvc.perform(get(AUTH + "/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk());
    }

    private void expectRejected(String token) throws Exception {
        mockMvc.perform(get(AUTH + "/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer error=\"invalid_token\""))
                .andExpect(jsonPath("$.detail").value("The access token is missing, invalid or expired."));
    }
}
