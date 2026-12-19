package com.itsupport.commandcenter.identity.application;

import java.net.URI;
import java.time.Duration;
import java.util.Objects;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Authentication settings ({@code app.security.*}, ADR-019). Defaults live in {@code application.yml};
 * nothing here is a secret. The signing key itself is never a property value: only the path of the
 * file that holds it ({@code APP_SECURITY_JWT_PRIVATE_KEY_FILE}).
 *
 * @param allowedOrigin       the SPA origin ({@code scheme://host[:port]}); {@code /auth/refresh} and
 *                            {@code /auth/logout} require a matching {@code Origin} header
 * @param refreshCookieSecure {@code Secure} attribute of the refresh cookie; false only in {@code local}
 * @param publicApiDocs       serve {@code /api/docs} without authentication (true only in {@code local})
 * @param jwt                 token settings
 * @param lockout             failed sign-in lockout
 */
@ConfigurationProperties(prefix = "app.security")
public record AuthProperties(String allowedOrigin, boolean refreshCookieSecure, boolean publicApiDocs, Jwt jwt,
        Lockout lockout) {

    /** Access tokens never live longer than this (ADR-019). */
    public static final Duration MAX_ACCESS_TTL = Duration.ofMinutes(15);
    /** Allowed clock skew is capped (ADR-019: at most 30 s). */
    public static final Duration MAX_CLOCK_SKEW = Duration.ofSeconds(30);

    public AuthProperties {
        allowedOrigin = requireOrigin(allowedOrigin);
        Objects.requireNonNull(jwt, "app.security.jwt");
        Objects.requireNonNull(lockout, "app.security.lockout");
    }

    /**
     * @param issuer              {@code iss} of issued tokens, required on received ones
     * @param audience            {@code aud} of issued tokens, required on received ones
     * @param accessTtl           access-token lifetime (positive, at most 15 min)
     * @param refreshTtl          absolute refresh-token lifetime
     * @param refreshIdleTtl      idle refresh-token lifetime (at most the absolute one)
     * @param clockSkew           tolerance on {@code exp}/{@code nbf} (at most 30 s)
     * @param privateKeyFile      PKCS#8 PEM file of the P-256 signing key (env var / Docker secret)
     * @param ephemeralKeyAllowed without a key file, generate a throw-away key (only in {@code local})
     */
    public record Jwt(String issuer, String audience, Duration accessTtl, Duration refreshTtl, Duration refreshIdleTtl,
            Duration clockSkew, String privateKeyFile, boolean ephemeralKeyAllowed) {

        public Jwt {
            issuer = requireText(issuer, "app.security.jwt.issuer");
            audience = requireText(audience, "app.security.jwt.audience");
            requirePositive(accessTtl, "app.security.jwt.access-ttl");
            if (accessTtl.compareTo(MAX_ACCESS_TTL) > 0) {
                throw new IllegalArgumentException("app.security.jwt.access-ttl must be at most 15 minutes");
            }
            requirePositive(refreshTtl, "app.security.jwt.refresh-ttl");
            requirePositive(refreshIdleTtl, "app.security.jwt.refresh-idle-ttl");
            if (refreshIdleTtl.compareTo(refreshTtl) > 0) {
                throw new IllegalArgumentException("app.security.jwt.refresh-idle-ttl must not exceed refresh-ttl");
            }
            Objects.requireNonNull(clockSkew, "app.security.jwt.clock-skew");
            if (clockSkew.isNegative() || clockSkew.compareTo(MAX_CLOCK_SKEW) > 0) {
                throw new IllegalArgumentException("app.security.jwt.clock-skew must be between 0 and 30 seconds");
            }
            privateKeyFile = privateKeyFile == null || privateKeyFile.isBlank() ? null : privateKeyFile.strip();
        }
    }

    /**
     * @param maxAttempts consecutive failures that lock the account (5)
     * @param duration    lock duration (15 min)
     */
    public record Lockout(int maxAttempts, Duration duration) {

        public Lockout {
            if (maxAttempts < 1) {
                throw new IllegalArgumentException("app.security.lockout.max-attempts must be at least 1");
            }
            requirePositive(duration, "app.security.lockout.duration");
        }
    }

    private static String requireOrigin(String origin) {
        String value = requireText(origin, "app.security.allowed-origin (APP_SECURITY_ALLOWED_ORIGIN)");
        URI uri;
        try {
            uri = URI.create(value);
        } catch (IllegalArgumentException invalid) {
            throw new IllegalArgumentException("app.security.allowed-origin is not a valid origin", invalid);
        }
        boolean httpScheme = "https".equals(uri.getScheme()) || "http".equals(uri.getScheme());
        boolean bare = (uri.getRawPath() == null || uri.getRawPath().isEmpty()) && uri.getRawQuery() == null
                && uri.getRawFragment() == null && uri.getRawUserInfo() == null;
        if (!httpScheme || uri.getHost() == null || !bare) {
            throw new IllegalArgumentException("app.security.allowed-origin must be scheme://host[:port] without a path");
        }
        return value;
    }

    private static String requireText(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " must be set");
        }
        return value.strip();
    }

    private static void requirePositive(Duration value, String name) {
        Objects.requireNonNull(value, name);
        if (value.isNegative() || value.isZero()) {
            throw new IllegalArgumentException(name + " must be positive");
        }
    }
}
