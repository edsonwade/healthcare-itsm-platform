package com.itsupport.commandcenter.ticket.domain;

import com.itsupport.commandcenter.shared.persistence.CreationAuditedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * A user's favorite ({@code favorites}): exactly one ticket or one knowledge article
 * ({@code ck_favorites_one_target}). This module writes ticket favorites only.
 */
@Entity
@Table(name = "favorites")
public class Favorite extends CreationAuditedEntity {

    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "app_user_id", nullable = false, updatable = false)
    private UUID appUserId;

    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "ticket_id", updatable = false)
    private UUID ticketId;

    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "knowledge_article_id", updatable = false)
    private UUID knowledgeArticleId;

    /** For JPA only. */
    protected Favorite() {
    }

    private Favorite(UUID id, UUID appUserId, UUID ticketId) {
        super(id);
        this.appUserId = Objects.requireNonNull(appUserId, "appUserId");
        this.ticketId = Objects.requireNonNull(ticketId, "ticketId");
    }

    public static Favorite ofTicket(UUID id, UUID appUserId, UUID ticketId) {
        return new Favorite(id, appUserId, ticketId);
    }

    public UUID getAppUserId() {
        return appUserId;
    }

    public UUID getTicketId() {
        return ticketId;
    }

    public UUID getKnowledgeArticleId() {
        return knowledgeArticleId;
    }
}
