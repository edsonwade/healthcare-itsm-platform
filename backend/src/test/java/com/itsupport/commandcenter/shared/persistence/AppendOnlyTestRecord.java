package com.itsupport.commandcenter.shared.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Test-only entity on the append-only {@code audit_logs} table, to exercise {@link CreationAuditedEntity}. */
@Entity
@Table(name = "audit_logs")
class AppendOnlyTestRecord extends CreationAuditedEntity {

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    @Column(name = "action", nullable = false, length = 60)
    private String action;

    @Column(name = "outcome", nullable = false, length = 30)
    private String outcome;

    protected AppendOnlyTestRecord() {
    }

    AppendOnlyTestRecord(UUID id, Instant occurredAt, String action) {
        super(id);
        this.occurredAt = occurredAt;
        this.action = action;
        this.outcome = "SUCCESS";
    }
}
