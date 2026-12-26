package com.itsupport.commandcenter.identity.domain;

import com.itsupport.commandcenter.shared.error.InvalidArgumentException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.data.domain.Persistable;

/**
 * An access token revoked before its expiry ({@code auth_revoked_access_tokens}, ADR-019),
 * identified by its {@code jti}. Kept only until {@code expiresAt}; a purge job removes it afterwards.
 */
@Entity
@Table(name = "auth_revoked_access_tokens")
public class RevokedAccessToken implements Persistable<String> {

    /** Maximum {@code jti} length (column size). */
    public static final int MAX_JTI_LENGTH = 64;

    @Id
    @Column(name = "jti", nullable = false, length = MAX_JTI_LENGTH, updatable = false)
    private String jti;

    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "app_user_id", nullable = false, updatable = false)
    private UUID appUserId;

    @Column(name = "revoked_at", nullable = false, updatable = false)
    private Instant revokedAt;

    @Column(name = "expires_at", nullable = false, updatable = false)
    private Instant expiresAt;

    @Transient
    private boolean isNew = true;

    /** For JPA only. */
    protected RevokedAccessToken() {
    }

    public RevokedAccessToken(String jti, UUID appUserId, Instant revokedAt, Instant expiresAt) {
        Objects.requireNonNull(jti, "jti");
        if (jti.isBlank() || jti.length() > MAX_JTI_LENGTH) {
            throw new InvalidArgumentException("jti.length", MAX_JTI_LENGTH);
        }
        this.jti = jti;
        this.appUserId = Objects.requireNonNull(appUserId, "appUserId");
        this.revokedAt = Objects.requireNonNull(revokedAt, "revokedAt");
        this.expiresAt = Objects.requireNonNull(expiresAt, "expiresAt");
    }

    @Override
    public String getId() {
        return jti;
    }

    @Override
    public boolean isNew() {
        return isNew;
    }

    @PostLoad
    @PostPersist
    void markNotNew() {
        this.isNew = false;
    }

    public UUID getAppUserId() {
        return appUserId;
    }

    public Instant getRevokedAt() {
        return revokedAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    @Override
    public boolean equals(Object other) {
        return this == other || (other instanceof RevokedAccessToken that && jti != null && jti.equals(that.jti));
    }

    @Override
    public int hashCode() {
        return RevokedAccessToken.class.hashCode();
    }
}
