package com.itsupport.commandcenter.identity.application;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * An authentication event, published for the audit module (TASK-013, ADR-019: every auth event is
 * audited). Never carries a password or a token.
 *
 * @param type     what happened
 * @param userId   the account concerned; null when the username is unknown
 * @param username the normalized username that was presented (login events only), else null
 * @param occurredAt when it happened (application clock)
 */
public record SecurityEvent(Type type, UUID userId, String username, Instant occurredAt) {

    public enum Type {
        LOGIN_SUCCEEDED,
        LOGIN_FAILED,
        ACCOUNT_LOCKED,
        TOKEN_REFRESHED,
        REFRESH_TOKEN_REUSE_DETECTED,
        LOGGED_OUT,
        PASSWORD_CHANGED
    }

    public SecurityEvent {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(occurredAt, "occurredAt");
    }
}
