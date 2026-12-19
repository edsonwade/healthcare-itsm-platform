package com.itsupport.commandcenter.ticket.domain;

import com.itsupport.commandcenter.shared.persistence.CreationAuditedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * One row of {@code ticket_status_history}: append-only, written by the {@link Ticket} aggregate
 * for its registration ({@code previousStatus} null) and for every transition, never updated.
 * The {@code ticket_id} column is written through the ticket's collection.
 */
@Entity
@Immutable
@Table(name = "ticket_status_history")
public class TicketStatusHistory extends CreationAuditedEntity {

    public static final int REASON_MAX = 500;
    public static final int NOTE_MAX = 2000;
    public static final int ACTOR_MAX = 100;

    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "ticket_id", nullable = false, insertable = false, updatable = false)
    private UUID ticketId;

    @Enumerated(EnumType.STRING)
    @Column(name = "previous_status", updatable = false, length = 30)
    private TicketStatus previousStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "new_status", nullable = false, updatable = false, length = 30)
    private TicketStatus newStatus;

    @Column(name = "changed_at", nullable = false, updatable = false)
    private Instant changedAt;

    @Column(name = "changed_by", nullable = false, updatable = false, length = ACTOR_MAX)
    private String changedBy;

    @Column(name = "reason", updatable = false, length = REASON_MAX)
    private String reason;

    @Column(name = "change_note", updatable = false, length = NOTE_MAX)
    private String changeNote;

    /** For JPA only. */
    protected TicketStatusHistory() {
    }

    TicketStatusHistory(UUID id, UUID ticketId, TicketStatus previousStatus, TicketStatus newStatus,
            Instant changedAt, String changedBy, String reason, String changeNote) {
        super(id);
        this.ticketId = ticketId;
        this.previousStatus = previousStatus;
        this.newStatus = newStatus;
        this.changedAt = changedAt;
        this.changedBy = changedBy;
        this.reason = reason;
        this.changeNote = changeNote;
    }

    public UUID getTicketId() {
        return ticketId;
    }

    /** Null only for the row written when the ticket was registered. */
    public TicketStatus getPreviousStatus() {
        return previousStatus;
    }

    public TicketStatus getNewStatus() {
        return newStatus;
    }

    public Instant getChangedAt() {
        return changedAt;
    }

    public String getChangedBy() {
        return changedBy;
    }

    public String getReason() {
        return reason;
    }

    public String getChangeNote() {
        return changeNote;
    }
}
