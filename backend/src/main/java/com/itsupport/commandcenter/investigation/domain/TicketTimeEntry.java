package com.itsupport.commandcenter.investigation.domain;

import com.itsupport.commandcenter.shared.error.DomainRuleViolationException;
import com.itsupport.commandcenter.shared.persistence.CreationAuditedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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
 * Time a ticket spent in one Kanban stage ({@code ticket_time_entries}): one interval per status
 * entry. The interval is open while the ticket is in the stage and is closed, with its duration in
 * seconds, by the next transition. A ticket has at most one open entry
 * ({@code uk_time_entries_one_open}). The status is the ticket status name.
 */
@Entity
@Table(name = "ticket_time_entries")
public class TicketTimeEntry extends CreationAuditedEntity {

    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "ticket_id", nullable = false, updatable = false)
    private UUID ticketId;

    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "cycle_id", updatable = false)
    private UUID cycleId;

    @Column(name = "status", nullable = false, updatable = false, length = 30)
    private String status;

    @Column(name = "entered_at", nullable = false, updatable = false)
    private Instant enteredAt;

    @Column(name = "exited_at")
    private Instant exitedAt;

    @Column(name = "duration_seconds")
    private Long durationSeconds;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @LastModifiedBy
    @Column(name = "updated_by", nullable = false, length = 100)
    private String updatedBy;

    /** For JPA only. */
    protected TicketTimeEntry() {
    }

    private TicketTimeEntry(UUID id, UUID ticketId, UUID cycleId, String status, Instant enteredAt) {
        super(id);
        this.ticketId = Objects.requireNonNull(ticketId, "ticketId");
        this.cycleId = cycleId;
        this.status = Objects.requireNonNull(status, "status");
        this.enteredAt = Objects.requireNonNull(enteredAt, "enteredAt");
    }

    /** Opens the interval of a stage the ticket entered at {@code at}; {@code cycleId} may be null. */
    public static TicketTimeEntry enter(UUID id, UUID ticketId, UUID cycleId, String status, Instant at) {
        return new TicketTimeEntry(id, ticketId, cycleId, status, at);
    }

    /**
     * Closes the interval when the ticket leaves the stage at {@code at}.
     *
     * @throws DomainRuleViolationException when it is already closed or {@code at} is before the entry
     */
    public void exit(Instant at) {
        Objects.requireNonNull(at, "at");
        if (!isOpen()) {
            throw new DomainRuleViolationException("The time entry is already closed.");
        }
        if (at.isBefore(enteredAt)) {
            throw new DomainRuleViolationException("A ticket cannot leave a stage before it entered it.");
        }
        this.exitedAt = at;
        this.durationSeconds = Duration.between(enteredAt, at).toSeconds();
    }

    public boolean isOpen() {
        return exitedAt == null;
    }

    /** Seconds in the stage: the stored duration, or up to {@code now} while the ticket is still in it. */
    public long secondsUntil(Instant now) {
        if (!isOpen()) {
            return durationSeconds;
        }
        return now.isBefore(enteredAt) ? 0 : Duration.between(enteredAt, now).toSeconds();
    }

    public UUID getTicketId() {
        return ticketId;
    }

    public UUID getCycleId() {
        return cycleId;
    }

    public String getStatus() {
        return status;
    }

    public Instant getEnteredAt() {
        return enteredAt;
    }

    public Instant getExitedAt() {
        return exitedAt;
    }

    public Long getDurationSeconds() {
        return durationSeconds;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public String getUpdatedBy() {
        return updatedBy;
    }
}
