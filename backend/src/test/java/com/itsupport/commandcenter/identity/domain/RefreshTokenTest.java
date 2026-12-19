package com.itsupport.commandcenter.identity.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RefreshTokenTest {

    private static final Instant NOW = Instant.parse("2026-12-13T09:00:00Z");
    private static final Duration ABSOLUTE = Duration.ofHours(8);
    private static final Duration IDLE = Duration.ofMinutes(30);
    private static final UUID USER = UUID.fromString("01938f00-0000-7000-8000-0000000000aa");

    private static RefreshToken issue() {
        return RefreshToken.issue(UUID.randomUUID(), USER, UUID.randomUUID(),
                TokenHashing.sha256Hex(TokenHashing.newRawToken()), NOW, ABSOLUTE, IDLE);
    }

    @Test
    void refusesAnythingButTheSha256OfTheToken() {
        String raw = TokenHashing.newRawToken();
        assertThatThrownBy(() -> RefreshToken.issue(UUID.randomUUID(), USER, UUID.randomUUID(), raw, NOW, ABSOLUTE, IDLE))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageNotContaining(raw);
    }

    @Test
    void issueSetsAbsoluteAndIdleExpiry() {
        RefreshToken token = issue();
        assertThat(token.getIssuedAt()).isEqualTo(NOW);
        assertThat(token.getExpiresAt()).isEqualTo(NOW.plus(ABSOLUTE));
        assertThat(token.getIdleExpiresAt()).isEqualTo(NOW.plus(IDLE));
        assertThat(token.isActive(NOW)).isTrue();
        assertThat(token.isActive(NOW.plus(IDLE))).as("idle deadline is exclusive").isFalse();
    }

    @Test
    void idleExpiryNeverExceedsTheAbsoluteExpiry() {
        RefreshToken token = RefreshToken.issue(UUID.randomUUID(), USER, UUID.randomUUID(),
                TokenHashing.sha256Hex("x"), NOW, Duration.ofMinutes(10), IDLE);
        assertThat(token.getIdleExpiresAt()).isEqualTo(token.getExpiresAt());
    }

    @Test
    void rotationKeepsFamilyAndAbsoluteExpiryAndRevokesThePredecessor() {
        RefreshToken token = issue();
        Instant later = NOW.plus(Duration.ofMinutes(20));
        UUID successorId = UUID.randomUUID();

        RefreshToken successor = token.rotate(successorId, TokenHashing.sha256Hex("next"), later, IDLE);

        assertThat(successor.getId()).isEqualTo(successorId);
        assertThat(successor.getFamilyId()).isEqualTo(token.getFamilyId());
        assertThat(successor.getAppUserId()).isEqualTo(USER);
        assertThat(successor.getExpiresAt()).as("refresh never extends the login").isEqualTo(token.getExpiresAt());
        assertThat(successor.getIdleExpiresAt()).isEqualTo(later.plus(IDLE));
        assertThat(token.getRevokeReason()).isEqualTo(RevokeReason.ROTATED);
        assertThat(token.getRevokedAt()).isEqualTo(later);
        assertThat(token.getLastUsedAt()).isEqualTo(later);
        assertThat(token.getReplacedById()).isEqualTo(successorId);
        assertThat(token.isActive(later)).isFalse();
    }

    @Test
    void reusingARotatedOrExpiredTokenFails() {
        RefreshToken token = issue();
        token.rotate(UUID.randomUUID(), TokenHashing.sha256Hex("next"), NOW.plusSeconds(60), IDLE);
        assertThatThrownBy(() -> token.rotate(UUID.randomUUID(), TokenHashing.sha256Hex("again"), NOW.plusSeconds(90), IDLE))
                .as("rotated token presented again")
                .isInstanceOf(IllegalStateException.class);

        RefreshToken idle = issue();
        assertThatThrownBy(() -> idle.rotate(UUID.randomUUID(), TokenHashing.sha256Hex("late"), NOW.plus(IDLE), IDLE))
                .as("idle-expired token")
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void revokeKeepsTheFirstReason() {
        RefreshToken token = issue();
        token.revoke(NOW.plusSeconds(5), RevokeReason.REUSE_DETECTED);
        token.revoke(NOW.plusSeconds(9), RevokeReason.LOGOUT);
        assertThat(token.getRevokeReason()).isEqualTo(RevokeReason.REUSE_DETECTED);
        assertThat(token.getRevokedAt()).isEqualTo(NOW.plusSeconds(5));
    }
}
