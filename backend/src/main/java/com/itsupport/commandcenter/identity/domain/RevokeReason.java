package com.itsupport.commandcenter.identity.domain;

/** Why a refresh token stopped being usable ({@code auth_refresh_tokens.revoke_reason}). */
public enum RevokeReason {
    LOGOUT,
    /** Replaced by its successor on a normal refresh. */
    ROTATED,
    /** A rotated or revoked token was presented again: the whole family is revoked. */
    REUSE_DETECTED,
    PASSWORD_CHANGED,
    USER_DISABLED,
    EXPIRED,
    ADMIN
}
