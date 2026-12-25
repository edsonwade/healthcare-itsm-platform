package com.itsupport.commandcenter.knowledge.domain;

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

/**
 * A ticket related to an article ({@code knowledge_article_tickets}): inserted or deleted, never
 * updated.
 */
@Entity
@Table(name = "knowledge_article_tickets")
@EntityListeners(AuditingEntityListener.class)
public class KnowledgeArticleTicket implements Persistable<KnowledgeArticleTicket.Key> {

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
    protected KnowledgeArticleTicket() {
    }

    public KnowledgeArticleTicket(UUID articleId, UUID ticketId) {
        this.id = new Key(articleId, ticketId);
    }

    @Override
    public Key getId() {
        return id;
    }

    public UUID getTicketId() {
        return id.ticketId;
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

    /** Composite key (article_id, ticket_id). */
    @Embeddable
    public static class Key implements Serializable {

        @JdbcTypeCode(SqlTypes.UUID)
        @Column(name = "article_id", nullable = false, updatable = false)
        private UUID articleId;

        @JdbcTypeCode(SqlTypes.UUID)
        @Column(name = "ticket_id", nullable = false, updatable = false)
        private UUID ticketId;

        /** For JPA only. */
        protected Key() {
        }

        public Key(UUID articleId, UUID ticketId) {
            this.articleId = Objects.requireNonNull(articleId, "articleId");
            this.ticketId = Objects.requireNonNull(ticketId, "ticketId");
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Key key && articleId.equals(key.articleId) && ticketId.equals(key.ticketId);
        }

        @Override
        public int hashCode() {
            return Objects.hash(articleId, ticketId);
        }
    }
}
