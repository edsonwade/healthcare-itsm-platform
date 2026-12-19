package com.itsupport.commandcenter.identity.application.command;

import java.time.Instant;
import java.util.UUID;

/**
 * Sign-out. Both parts are optional: the refresh token from the cookie (its family is revoked) and
 * the still-valid access token of the caller (its {@code jti} is deny-listed until it expires).
 * {@link #toString()} never prints the refresh token.
 */
public record LogoutCommand(String refreshToken, AccessTokenRef accessToken) {

    /** The caller's validated access token. */
    public record AccessTokenRef(String jti, UUID userId, Instant expiresAt) {
    }

    @Override
    public String toString() {
        return "LogoutCommand[refreshToken=" + (refreshToken == null ? "<none>" : "<hidden>") + ", accessToken="
                + accessToken + "]";
    }
}
