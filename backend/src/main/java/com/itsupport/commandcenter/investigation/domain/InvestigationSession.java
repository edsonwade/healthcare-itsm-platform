package com.itsupport.commandcenter.investigation.domain;

import com.itsupport.commandcenter.shared.error.ConflictException;
import com.itsupport.commandcenter.shared.error.DomainRuleViolationException;
import com.itsupport.commandcenter.shared.persistence.CreationAuditedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.LastModifiedDate;

/**
 * One working interval of a user on an investigation ({@code ticket_investigation_sessions}). It is
 * running until it ends, by a pause or a stop; it then never changes again. Resuming opens a new
 * interval, so active working time is the sum of the intervals. A user has at most one running
 * interval (enforced by the application and by {@code uk_inv_sessions_one_running}).
 */
@Entity
@Table(name = "ticket_investigation_sessions")
public class InvestigationSession extends CreationAuditedEntity {

    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "investigation_id", nullable = false, updatable = false)
    private UUID investigationId;

    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "app_user_id", nullable = false, updatable = false)
    private UUID appUserId;

    @Column(name = "started_at", nullable = false, updatable = false)
    private Instant startedAt;

    @Column(name = "stopped_at")
    private Instant stoppedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "end_kind", length = 30)
    private SessionEndKind endKind;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @LastModifiedBy
    @Column(name = "updated_by", nullable = false, length = 100)
    private String updatedBy;

    /** For JPA only. */
    protected InvestigationSession() {
    }

    private InvestigationSession(UUID id, UUID investigationId, UUID appUserId, Instant startedAt) {
        super(id);
        this.investigationId = Objects.requireNonNull(investigationId, "investigationId");
        this.appUserId = Objects.requireNonNull(appUserId, "appUserId");
        this.startedAt = Objects.requireNonNull(startedAt, "startedAt");
    }

    /** Opens a running interval for {@code appUserId}, starting at {@code at}. */
    public static InvestigationSession start(UUID id, UUID investigationId, UUID appUserId, Instant at) {
        return new InvestigationSession(id, investigationId, appUserId, at);
    }

    /**
     * Ends the running interval.
     *
     * @throws ConflictException when it has already ended
     * @throws DomainRuleViolationException when {@code at} is before the start
     */
    public void end(SessionEndKind kind, Instant at) {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(at, "at");
        if (!isRunning()) {
            throw new ConflictException("The session has already ended.");
        }
        if (at.isBefore(startedAt)) {
            throw new DomainRuleViolationException("A session cannot end before it started.");
        }
        this.stoppedAt = at;
        this.endKind = kind;
    }

    public boolean isRunning() {
        return stoppedAt == null;
    }

    /** Working seconds of this interval: up to its end, or up to {@code now} while it runs. */
    public long workedSeconds(Instant now) {
        Instant end = isRunning() ? now : stoppedAt;
        return end.isBefore(startedAt) ? 0 : Duration.between(startedAt, end).toSeconds();
    }

    public UUID getInvestigationId() {
        return investigationId;
    }

    public UUID getAppUserId() {
        return appUserId;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public Instant getStoppedAt() {
        return stoppedAt;
    }

    public SessionEndKind getEndKind() {
        return endKind;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public String getUpdatedBy() {
        return updatedBy;
    }
}
