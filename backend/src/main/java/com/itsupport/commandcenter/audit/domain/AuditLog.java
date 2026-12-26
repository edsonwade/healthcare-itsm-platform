package com.itsupport.commandcenter.audit.domain;

import com.itsupport.commandcenter.shared.error.InvalidArgumentException;
import com.itsupport.commandcenter.shared.persistence.CreationAuditedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * One row of the append-only audit trail (DATABASE_ARCHITECTURE.md §9, SECURITY_ARCHITECTURE.md §7).
 *
 * <p>Written once and never changed: the entity is {@link Immutable}, has no setters and every column
 * is {@code updatable = false}. No foreign keys, so a row survives the deletion of what it describes.
 * Free text is cleaned before it is stored (control characters removed, length capped); the
 * {@code summary} is written by the application, never copied from a request, so it cannot carry
 * a password or token.
 */
@Entity
@Immutable
@Table(name = "audit_logs")
public class AuditLog extends CreationAuditedEntity {

    public static final int MAX_ACTION = 60;
    public static final int MAX_ACTOR_NAME = 100;
    public static final int MAX_ENTITY_TYPE = 60;
    public static final int MAX_IP_ADDRESS = 45;
    public static final int MAX_SUMMARY = 1000;

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;

    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "actor_id", updatable = false)
    private UUID actorId;

    @Column(name = "actor_name", length = MAX_ACTOR_NAME, updatable = false)
    private String actorName;

    @Column(name = "action", nullable = false, length = MAX_ACTION, updatable = false)
    private String action;

    @Enumerated(EnumType.STRING)
    @Column(name = "outcome", nullable = false, length = 30, updatable = false)
    private AuditOutcome outcome;

    @Column(name = "entity_type", length = MAX_ENTITY_TYPE, updatable = false)
    private String entityType;

    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "entity_id", updatable = false)
    private UUID entityId;

    @Column(name = "ip_address", length = MAX_IP_ADDRESS, updatable = false)
    private String ipAddress;

    @Column(name = "summary", length = MAX_SUMMARY, updatable = false)
    private String summary;

    /** For JPA only. */
    protected AuditLog() {
    }

    private AuditLog(UUID id, Instant occurredAt, String action, AuditOutcome outcome) {
        super(id);
        this.occurredAt = Objects.requireNonNull(occurredAt, "occurredAt");
        String cleanAction = clean(action, MAX_ACTION);
        if (cleanAction == null) {
            throw new InvalidArgumentException("audit.action.blank");
        }
        this.action = cleanAction;
        this.outcome = Objects.requireNonNull(outcome, "outcome");
    }

    /** Starts a new entry; optional parts are added with the {@code with*} methods before saving. */
    public static AuditLog record(UUID id, Instant occurredAt, String action, AuditOutcome outcome) {
        return new AuditLog(id, occurredAt, action, outcome);
    }

    public AuditLog withActor(UUID actorId, String actorName) {
        this.actorId = actorId;
        this.actorName = clean(actorName, MAX_ACTOR_NAME);
        return this;
    }

    public AuditLog withEntity(String entityType, UUID entityId) {
        this.entityType = clean(entityType, MAX_ENTITY_TYPE);
        this.entityId = entityId;
        return this;
    }

    public AuditLog withIpAddress(String ipAddress) {
        this.ipAddress = clean(ipAddress, MAX_IP_ADDRESS);
        return this;
    }

    public AuditLog withSummary(String summary) {
        this.summary = clean(summary, MAX_SUMMARY);
        return this;
    }

    /**
     * Strips control characters (no forged line breaks in exports or logs), trims and caps the
     * length; blank becomes null.
     */
    static String clean(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        String visible = value.replaceAll("\\p{Cntrl}", "").strip();
        if (visible.isEmpty()) {
            return null;
        }
        return visible.length() <= maxLength ? visible : visible.substring(0, maxLength);
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }

    public UUID getActorId() {
        return actorId;
    }

    public String getActorName() {
        return actorName;
    }

    public String getAction() {
        return action;
    }

    public AuditOutcome getOutcome() {
        return outcome;
    }

    public String getEntityType() {
        return entityType;
    }

    public UUID getEntityId() {
        return entityId;
    }

    public String getIpAddress() {
        return ipAddress;
    }

    public String getSummary() {
        return summary;
    }
}
