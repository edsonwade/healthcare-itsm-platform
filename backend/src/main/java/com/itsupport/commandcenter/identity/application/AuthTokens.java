package com.itsupport.commandcenter.identity.application;

import java.time.Instant;
import java.util.Objects;

/**
 * Result of a login, refresh or password change: the access token for the response body and the
 * raw refresh token for the HttpOnly cookie (only its hash is stored). {@link #toString()} never
 * prints either token.
 */
public record AuthTokens(String accessToken, Instant accessTokenExpiresAt, long accessTokenTtlSeconds,
        String refreshToken, Instant refreshTokenExpiresAt, boolean passwordChangeRequired) {

    public AuthTokens {
        Objects.requireNonNull(accessToken, "accessToken");
        Objects.requireNonNull(accessTokenExpiresAt, "accessTokenExpiresAt");
        Objects.requireNonNull(refreshToken, "refreshToken");
        Objects.requireNonNull(refreshTokenExpiresAt, "refreshTokenExpiresAt");
    }

    @Override
    public String toString() {
        return "AuthTokens[accessTokenExpiresAt=" + accessTokenExpiresAt + ", refreshTokenExpiresAt="
                + refreshTokenExpiresAt + ", passwordChangeRequired=" + passwordChangeRequired + "]";
    }
}
