package com.itsupport.commandcenter.shared.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.LastModifiedDate;

/**
 * Base for mutable tables: {@code created_*} and {@code updated_*} filled by JPA auditing, and the
 * {@code version} column for optimistic locking (DATABASE_ARCHITECTURE.md §2, §7). On insert the
 * {@code updated_*} fields equal the {@code created_*} fields.
 */
@MappedSuperclass
public abstract class AuditedEntity extends CreationAuditedEntity {

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @LastModifiedBy
    @Column(name = "updated_by", nullable = false, length = 100)
    private String updatedBy;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    /** For JPA only. */
    protected AuditedEntity() {
    }

    protected AuditedEntity(UUID id) {
        super(id);
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public String getUpdatedBy() {
        return updatedBy;
    }

    public Long getVersion() {
        return version;
    }
}
