package com.itsupport.commandcenter.realtime.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import com.itsupport.commandcenter.shared.persistence.BaseEntity;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * A stored notification for one user (TASK-052). Rows are created on domain events (after commit)
 * and only updated to mark them read. The realtime module owns this table.
 */
@Entity
@Table(name = "notifications")
public class Notification extends BaseEntity {

    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, updatable = false, length = 30)
    private NotificationType type;

    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "ticket_id", updatable = false)
    private UUID ticketId;

    @Column(name = "title", nullable = false, updatable = false, length = 300)
    private String title;

    @Column(name = "body", updatable = false, length = 2000)
    private String body;

    @Column(name = "group_key", updatable = false, length = 100)
    private String groupKey;

    @Column(name = "is_read", nullable = false)
    private boolean read;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Notification() {
    }

    public Notification(UUID id, UUID userId, NotificationType type, UUID ticketId,
            String title, String body, String groupKey, Instant createdAt) {
        super(id);
        this.userId = Objects.requireNonNull(userId, "userId");
        this.type = Objects.requireNonNull(type, "type");
        this.ticketId = ticketId;
        this.title = Objects.requireNonNull(title, "title");
        this.body = body;
        this.groupKey = groupKey;
        this.read = false;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
    }

    public UUID getUserId() {
        return userId;
    }

    public NotificationType getType() {
        return type;
    }

    public UUID getTicketId() {
        return ticketId;
    }

    public String getTitle() {
        return title;
    }

    public String getBody() {
        return body;
    }

    public String getGroupKey() {
        return groupKey;
    }

    public boolean isRead() {
        return read;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void markRead() {
        this.read = true;
    }
}
