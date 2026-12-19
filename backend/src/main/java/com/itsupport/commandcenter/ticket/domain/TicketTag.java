package com.itsupport.commandcenter.ticket.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import java.io.Serializable;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.domain.Persistable;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

/** A tag on a ticket ({@code ticket_tags}): inserted or deleted, never updated. */
@Entity
@Table(name = "ticket_tags")
@EntityListeners(AuditingEntityListener.class)
public class TicketTag implements Persistable<TicketTag.Key> {

    @EmbeddedId
    private Key id;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @CreatedBy
    @Column(name = "created_by", nullable = false, updatable = false, length = 100)
    private String createdBy;

    @Transient
    private boolean isNew = true;

    /** For JPA only. */
    protected TicketTag() {
    }

    public TicketTag(UUID ticketId, UUID tagId) {
        this.id = new Key(ticketId, tagId);
    }

    @Override
    public Key getId() {
        return id;
    }

    public UUID getTagId() {
        return id.tagId;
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

    /** Composite key (ticket_id, tag_id). */
    @Embeddable
    public static class Key implements Serializable {

        @JdbcTypeCode(SqlTypes.UUID)
        @Column(name = "ticket_id", nullable = false, updatable = false)
        private UUID ticketId;

        @JdbcTypeCode(SqlTypes.UUID)
        @Column(name = "tag_id", nullable = false, updatable = false)
        private UUID tagId;

        /** For JPA only. */
        protected Key() {
        }

        public Key(UUID ticketId, UUID tagId) {
            this.ticketId = Objects.requireNonNull(ticketId, "ticketId");
            this.tagId = Objects.requireNonNull(tagId, "tagId");
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Key key && ticketId.equals(key.ticketId) && tagId.equals(key.tagId);
        }

        @Override
        public int hashCode() {
            return Objects.hash(ticketId, tagId);
        }
    }
}
