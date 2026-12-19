package com.itsupport.commandcenter.identity.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import org.junit.jupiter.api.Test;

/** ADR-019 limits are enforced at start-up, not only documented. */
class AuthPropertiesTest {

    private static final AuthProperties.Lockout LOCKOUT = new AuthProperties.Lockout(5, Duration.ofMinutes(15));

    @Test
    void acceptsTheDefaults() {
        AuthProperties properties = new AuthProperties(" https://itsupport.example.test ", true, false,
                jwt(Duration.ofMinutes(10), Duration.ofSeconds(30)), LOCKOUT);
        assertThat(properties.allowedOrigin()).isEqualTo("https://itsupport.example.test");
        assertThat(properties.jwt().privateKeyFile()).isNull();
    }

    @Test
    void accessTokensLiveAtMostFifteenMinutesAndSkewIsAtMostThirtySeconds() {
        assertThatThrownBy(() -> jwt(Duration.ofMinutes(16), Duration.ofSeconds(30)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("at most 15 minutes");
        assertThatThrownBy(() -> jwt(Duration.ofMinutes(10), Duration.ofSeconds(31)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("30 seconds");
        assertThatThrownBy(() -> jwt(Duration.ZERO, Duration.ofSeconds(30)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void idleLifetimeCannotExceedTheAbsoluteOne() {
        assertThatThrownBy(() -> new AuthProperties.Jwt("iss", "aud", Duration.ofMinutes(10), Duration.ofMinutes(30),
                Duration.ofHours(1), Duration.ofSeconds(30), null, false))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("refresh-idle-ttl");
    }

    @Test
    void theAllowedOriginMustBeABareHttpOrigin() {
        for (String origin : new String[] {"", "spa.test", "ftp://spa.test", "https://spa.test/app",
                "https://user@spa.test", "https://spa.test?x=1"}) {
            assertThatThrownBy(() -> new AuthProperties(origin, true, false,
                    jwt(Duration.ofMinutes(10), Duration.ofSeconds(30)), LOCKOUT))
                    .as(origin).isInstanceOf(IllegalArgumentException.class);
        }
        assertThatThrownBy(() -> new AuthProperties.Lockout(0, Duration.ofMinutes(15)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static AuthProperties.Jwt jwt(Duration accessTtl, Duration skew) {
        return new AuthProperties.Jwt("iss", "aud", accessTtl, Duration.ofHours(8), Duration.ofMinutes(30), skew,
                " ", false);
    }
}
