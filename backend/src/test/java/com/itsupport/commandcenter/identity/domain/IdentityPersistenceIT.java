package com.itsupport.commandcenter.identity.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.itsupport.commandcenter.config.JpaConfig;
import com.itsupport.commandcenter.shared.id.UuidGenerator;
import com.itsupport.commandcenter.support.MutableClock;
import com.itsupport.commandcenter.support.PostgresTestDatabase;
import jakarta.persistence.EntityManager;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Identity entities on the real PostgreSQL schema (Flyway V1 + V8, Hibernate {@code validate}).
 * Reads the stored columns with plain JDBC to prove what actually reaches the database.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("test")
@Import({JpaConfig.class, IdentityPersistenceIT.TestClockConfig.class})
class IdentityPersistenceIT {

    private static final Instant NOW = Instant.parse("2026-12-13T09:00:00Z");

    @TestConfiguration(proxyBeanMethods = false)
    static class TestClockConfig {
        @Bean
        MutableClock clock() {
            return new MutableClock(NOW);
        }
    }

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        PostgresTestDatabase.registerDataSource(registry);
    }

    private final AppUserRepository users;
    private final AnalystRepository analysts;
    private final RefreshTokenRepository refreshTokens;
    private final RevokedAccessTokenRepository revokedTokens;
    private final EntityManager entityManager;
    private final JdbcTemplate jdbc;
    private final UuidGenerator ids;

    @Autowired
    IdentityPersistenceIT(AppUserRepository users, AnalystRepository analysts, RefreshTokenRepository refreshTokens,
            RevokedAccessTokenRepository revokedTokens, EntityManager entityManager, JdbcTemplate jdbc,
            MutableClock clock) {
        this.users = users;
        this.analysts = analysts;
        this.refreshTokens = refreshTokens;
        this.revokedTokens = revokedTokens;
        this.entityManager = entityManager;
        this.jdbc = jdbc;
        this.ids = new UuidGenerator(clock);
    }

    private AppUser savedUser(Role role) {
        AppUser user = AppUser.create(ids.next(), "user-" + UUID.randomUUID(), "{argon2}stored-hash", "Test User",
                role, "UTC", true);
        users.saveAndFlush(user);
        entityManager.clear();
        return user;
    }

    @Test
    void appUserRoundTripsWithForcedChangeFlagAndTokenVersion() {
        AppUser user = savedUser(Role.OWNER);

        AppUser loaded = users.findByUsername(user.getUsername()).orElseThrow();
        assertThat(loaded.getRole()).isEqualTo(Role.OWNER);
        assertThat(loaded.isPasswordChangeRequired()).isTrue();
        assertThat(loaded.getTokenVersion()).isZero();
        assertThat(users.existsByRole(Role.OWNER)).isTrue();

        loaded.changePasswordHash("{argon2}new-hash");
        users.saveAndFlush(loaded);
        assertThat(jdbc.queryForMap(
                        "SELECT is_pwd_change_req, token_version, password_hash FROM app_users WHERE id = ?", user.getId()))
                .containsEntry("is_pwd_change_req", false)
                .containsEntry("token_version", 1L)
                .containsEntry("password_hash", "{argon2}new-hash");
    }

    @Test
    void analystLinksOptionallyToAnAccount() {
        AppUser user = savedUser(Role.ANALYST);
        Analyst linked = Analyst.create(ids.next(), user.getId(), " Ana Analyst ", "", null);
        Analyst standalone = Analyst.create(ids.next(), null, "No Account", "na@example.test", "Desk");
        analysts.saveAndFlush(linked);
        analysts.saveAndFlush(standalone);
        entityManager.clear();

        Analyst loaded = analysts.findByAppUserId(user.getId()).orElseThrow();
        assertThat(loaded.getFullName()).isEqualTo("Ana Analyst");
        assertThat(loaded.getEmail()).as("blank optional text stored as NULL").isNull();
        assertThat(analysts.findById(standalone.getId()).orElseThrow().getAppUserId()).isNull();
    }

    @Test
    void refreshTokenIsStoredOnlyAsItsSha256Hash() {
        AppUser user = savedUser(Role.ANALYST);
        String raw = TokenHashing.newRawToken();
        RefreshToken token = RefreshToken.issue(ids.next(), user.getId(), ids.next(), TokenHashing.sha256Hex(raw),
                NOW, Duration.ofHours(8), Duration.ofMinutes(30));
        refreshTokens.saveAndFlush(token);
        entityManager.clear();

        String stored = jdbc.queryForObject("SELECT token_hash FROM auth_refresh_tokens WHERE id = ?", String.class,
                token.getId());
        assertThat(stored).isEqualTo(TokenHashing.sha256Hex(raw)).isNotEqualTo(raw);
        Integer rowsWithRaw = jdbc.queryForObject(
                "SELECT COUNT(*) FROM auth_refresh_tokens WHERE token_hash = ?", Integer.class, raw);
        assertThat(rowsWithRaw).isZero();
        assertThat(refreshTokens.findByTokenHash(TokenHashing.sha256Hex(raw))).isPresent();
    }

    @Test
    void rotationPersistsBothTokensLinkedInOneFamily() {
        AppUser user = savedUser(Role.ANALYST);
        RefreshToken first = RefreshToken.issue(ids.next(), user.getId(), ids.next(),
                TokenHashing.sha256Hex(TokenHashing.newRawToken()), NOW, Duration.ofHours(8), Duration.ofMinutes(30));
        refreshTokens.saveAndFlush(first);

        RefreshToken second = first.rotate(ids.next(), TokenHashing.sha256Hex(TokenHashing.newRawToken()),
                NOW.plusSeconds(600), Duration.ofMinutes(30));
        refreshTokens.saveAndFlush(second);
        refreshTokens.saveAndFlush(first);
        entityManager.clear();

        assertThat(refreshTokens.findByFamilyId(first.getFamilyId())).hasSize(2);
        RefreshToken reloaded = refreshTokens.findById(first.getId()).orElseThrow();
        assertThat(reloaded.getRevokeReason()).isEqualTo(RevokeReason.ROTATED);
        assertThat(reloaded.getReplacedById()).isEqualTo(second.getId());
        assertThat(reloaded.getVersion()).isEqualTo(1);
        assertThat(refreshTokens.findByAppUserIdAndRevokedAtIsNull(user.getId()))
                .extracting(RefreshToken::getId).containsExactly(second.getId());
    }

    @Test
    void revokedAccessTokensArePurgedOnlyAfterExpiry() {
        AppUser user = savedUser(Role.VIEWER);
        RevokedAccessToken expired =
                new RevokedAccessToken(UUID.randomUUID().toString(), user.getId(), NOW.minusSeconds(900), NOW);
        RevokedAccessToken live = new RevokedAccessToken(UUID.randomUUID().toString(), user.getId(), NOW,
                NOW.plusSeconds(600));
        revokedTokens.saveAndFlush(expired);
        revokedTokens.saveAndFlush(live);

        assertThat(revokedTokens.deleteExpired(NOW)).isEqualTo(1);
        entityManager.clear();
        assertThat(revokedTokens.existsById(expired.getId())).isFalse();
        assertThat(revokedTokens.existsById(live.getId())).isTrue();
    }
}
