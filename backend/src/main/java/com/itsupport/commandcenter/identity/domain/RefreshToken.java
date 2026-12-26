package com.itsupport.commandcenter.identity.domain;

import com.itsupport.commandcenter.shared.error.InvalidArgumentException;
import com.itsupport.commandcenter.shared.error.InvalidStateException;
import com.itsupport.commandcenter.shared.persistence.CreationAuditedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * One issued refresh token ({@code auth_refresh_tokens}, ADR-019). Only the SHA-256 hash of the
 * raw value is held; constructing one from anything else fails.
 *
 * <p>Tokens of one login share a {@code familyId} and its absolute expiry: rotation issues a
 * successor with the same family and the same {@code expiresAt}, so refreshing never extends a
 * login beyond its absolute lifetime. Each use also has an idle deadline.
 */
@Entity
@Table(name = "auth_refresh_tokens")
public class RefreshToken extends CreationAuditedEntity {

    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "app_user_id", nullable = false, updatable = false)
    private UUID appUserId;

    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "family_id", nullable = false, updatable = false)
    private UUID familyId;

    @Column(name = "token_hash", nullable = false, length = 64, updatable = false)
    private String tokenHash;

    @Column(name = "issued_at", nullable = false, updatable = false)
    private Instant issuedAt;

    @Column(name = "expires_at", nullable = false, updatable = false)
    private Instant expiresAt;

    @Column(name = "idle_expires_at", nullable = false, updatable = false)
    private Instant idleExpiresAt;

    @Column(name = "last_used_at")
    private Instant lastUsedAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "revoke_reason", length = 30)
    private RevokeReason revokeReason;

    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "replaced_by_id")
    private UUID replacedById;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    /** For JPA only. */
    protected RefreshToken() {
    }

    private RefreshToken(UUID id, UUID appUserId, UUID familyId, String tokenHash, Instant issuedAt,
            Instant expiresAt, Instant idleExpiresAt) {
        super(id);
        this.appUserId = Objects.requireNonNull(appUserId, "appUserId");
        this.familyId = Objects.requireNonNull(familyId, "familyId");
        if (!TokenHashing.isSha256Hex(tokenHash)) {
            throw new InvalidArgumentException("refresh.hash.invalid");
        }
        this.tokenHash = tokenHash;
        this.issuedAt = Objects.requireNonNull(issuedAt, "issuedAt");
        this.expiresAt = Objects.requireNonNull(expiresAt, "expiresAt");
        this.idleExpiresAt = Objects.requireNonNull(idleExpiresAt, "idleExpiresAt");
        if (!expiresAt.isAfter(issuedAt) || !idleExpiresAt.isAfter(issuedAt) || idleExpiresAt.isAfter(expiresAt)) {
            throw new InvalidArgumentException("refresh.expiry.invalid");
        }
    }

    /** First token of a login: new family, absolute and idle expiry from now. */
    public static RefreshToken issue(UUID id, UUID appUserId, UUID familyId, String tokenHash, Instant now,
            Duration absoluteTtl, Duration idleTtl) {
        requirePositive(absoluteTtl, "absoluteTtl");
        requirePositive(idleTtl, "idleTtl");
        Instant expiresAt = now.plus(absoluteTtl);
        return new RefreshToken(id, appUserId, familyId, tokenHash, now, expiresAt, earliest(now.plus(idleTtl), expiresAt));
    }

    /**
     * Rotates this token: returns the successor (same user, family and absolute expiry) and marks this
     * one {@link RevokeReason#ROTATED}. Fails if this token is no longer active, which the caller
     * treats as reuse (revoke the whole family).
     */
    public RefreshToken rotate(UUID successorId, String successorHash, Instant now, Duration idleTtl) {
        requirePositive(idleTtl, "idleTtl");
        if (!isActive(now)) {
            throw new InvalidStateException("refresh.inactive");
        }
        RefreshToken successor = new RefreshToken(successorId, appUserId, familyId, successorHash, now, expiresAt,
                earliest(now.plus(idleTtl), expiresAt));
        this.lastUsedAt = now;
        this.revokedAt = now;
        this.revokeReason = RevokeReason.ROTATED;
        this.replacedById = successorId;
        return successor;
    }

    /** Revokes the token if it is not already revoked; the first reason is kept. */
    public void revoke(Instant now, RevokeReason reason) {
        Objects.requireNonNull(reason, "reason");
        if (revokedAt == null) {
            this.revokedAt = Objects.requireNonNull(now, "now");
            this.revokeReason = reason;
        }
    }

    /** Usable at {@code now}: not revoked, before both the absolute and the idle expiry. */
    public boolean isActive(Instant now) {
        return revokedAt == null && now.isBefore(expiresAt) && now.isBefore(idleExpiresAt);
    }

    private static Instant earliest(Instant a, Instant b) {
        return a.isBefore(b) ? a : b;
    }

    private static void requirePositive(Duration duration, String name) {
        Objects.requireNonNull(duration, name);
        if (duration.isNegative() || duration.isZero()) {
            throw new InvalidArgumentException("config.value.not-positive", name);
        }
    }

    public UUID getAppUserId() {
        return appUserId;
    }

    public UUID getFamilyId() {
        return familyId;
    }

    public String getTokenHash() {
        return tokenHash;
    }

    public Instant getIssuedAt() {
        return issuedAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getIdleExpiresAt() {
        return idleExpiresAt;
    }

    public Instant getLastUsedAt() {
        return lastUsedAt;
    }

    public Instant getRevokedAt() {
        return revokedAt;
    }

    public RevokeReason getRevokeReason() {
        return revokeReason;
    }

    public UUID getReplacedById() {
        return replacedById;
    }

    public Long getVersion() {
        return version;
    }
}
