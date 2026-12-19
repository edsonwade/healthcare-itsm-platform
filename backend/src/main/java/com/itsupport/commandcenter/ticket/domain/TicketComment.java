package com.itsupport.commandcenter.ticket.domain;

import com.itsupport.commandcenter.shared.error.DomainRuleViolationException;
import com.itsupport.commandcenter.shared.persistence.AuditedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * A personal comment on a ticket ({@code ticket_comments}). Editable by its author; the author is
 * {@code created_by}, filled by JPA auditing with the signed-in user's id.
 */
@Entity
@Table(name = "ticket_comments")
public class TicketComment extends AuditedEntity {

    public static final int BODY_MAX = 10_000;

    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "ticket_id", nullable = false, updatable = false)
    private UUID ticketId;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "body", nullable = false)
    private String body;

    /** For JPA only. */
    protected TicketComment() {
    }

    public TicketComment(UUID id, UUID ticketId, String body) {
        super(id);
        this.ticketId = Objects.requireNonNull(ticketId, "ticketId");
        edit(body);
    }

    public void edit(String body) {
        String text = Ticket.optionalText(body, BODY_MAX, "comment");
        if (text == null) {
            throw new DomainRuleViolationException("The comment is required.");
        }
        this.body = text;
    }

    public boolean isWrittenBy(String actor) {
        return actor != null && actor.equals(getCreatedBy());
    }

    public UUID getTicketId() {
        return ticketId;
    }

    public String getBody() {
        return body;
    }
}
