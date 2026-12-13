package com.itsupport.commandcenter.shared.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.MappedSuperclass;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

/**
 * Base for append-only tables ({@code *_history}, {@code audit_logs}, resolutions): only
 * {@code created_at} and {@code created_by}, filled by JPA auditing and never updated
 * (DATABASE_ARCHITECTURE.md §2, §9).
 */
@MappedSuperclass
@EntityListeners(AuditingEntityListener.class)
public abstract class CreationAuditedEntity extends BaseEntity {

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @CreatedBy
    @Column(name = "created_by", nullable = false, updatable = false, length = 100)
    private String createdBy;

    /** For JPA only. */
    protected CreationAuditedEntity() {
    }

    protected CreationAuditedEntity(UUID id) {
        super(id);
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public String getCreatedBy() {
        return createdBy;
    }
}
