package com.itsupport.commandcenter.investigation.domain;

import com.itsupport.commandcenter.shared.error.ConflictException;
import com.itsupport.commandcenter.shared.error.DomainRuleViolationException;
import com.itsupport.commandcenter.shared.persistence.AuditedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * An investigation of a ticket in one resolution cycle ({@code ticket_investigations}): the Doc §3.5
 * record (title, symptoms, notes, findings, root cause, actions taken). {@code startedAt} is the
 * first working session; {@code completedAt} is set once, when the investigation is completed, and
 * a completed investigation no longer changes.
 */
@Entity
@Table(name = "ticket_investigations")
public class Investigation extends AuditedEntity {

    public static final int TITLE_MAX = 255;
    public static final int TEXT_MAX = 20_000;

    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "ticket_id", nullable = false, updatable = false)
    private UUID ticketId;

    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "cycle_id", nullable = false, updatable = false)
    private UUID cycleId;

    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "analyst_id", updatable = false)
    private UUID analystId;

    @Column(name = "title", nullable = false, length = TITLE_MAX)
    private String title;

    @Enumerated(EnumType.STRING)
    @Column(name = "investigation_status", nullable = false, length = 30)
    private InvestigationStatus status;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "symptoms")
    private String symptoms;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "notes")
    private String notes;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "findings")
    private String findings;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "root_cause")
    private String rootCause;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "actions_taken")
    private String actionsTaken;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    /** For JPA only. */
    protected Investigation() {
    }

    private Investigation(UUID id, UUID ticketId, UUID cycleId, UUID analystId) {
        super(id);
        this.ticketId = Objects.requireNonNull(ticketId, "ticketId");
        this.cycleId = Objects.requireNonNull(cycleId, "cycleId");
        this.analystId = analystId;
        this.status = InvestigationStatus.OPEN;
    }

    /** Records a new, open investigation; {@code analystId} may be {@code null}. */
    public static Investigation record(UUID id, UUID ticketId, UUID cycleId, UUID analystId, InvestigationText text) {
        Investigation investigation = new Investigation(id, ticketId, cycleId, analystId);
        investigation.describe(text);
        return investigation;
    }

    /**
     * Replaces the Doc §3.5 text fields.
     *
     * @throws ConflictException when the investigation is completed
     * @throws DomainRuleViolationException when the title is missing or a field is too long
     */
    public void describe(InvestigationText text) {
        requireOpen();
        Objects.requireNonNull(text, "text");
        String requiredTitle = optionalText(text.title(), TITLE_MAX, "title");
        if (requiredTitle == null) {
            throw new DomainRuleViolationException("The title is required.");
        }
        this.title = requiredTitle;
        this.symptoms = optionalText(text.symptoms(), TEXT_MAX, "symptoms");
        this.notes = optionalText(text.notes(), TEXT_MAX, "notes");
        this.findings = optionalText(text.findings(), TEXT_MAX, "findings");
        this.rootCause = optionalText(text.rootCause(), TEXT_MAX, "root cause");
        this.actionsTaken = optionalText(text.actionsTaken(), TEXT_MAX, "actions taken");
    }

    /** Notes the first working session; later sessions keep the first start. */
    public void markWorkStarted(Instant at) {
        requireOpen();
        Objects.requireNonNull(at, "at");
        if (startedAt == null) {
            startedAt = at;
        }
    }

    /**
     * Completes the investigation. One never worked on in a session starts and completes at
     * {@code at} (the table requires a start for every completion).
     *
     * @throws ConflictException when it is already completed
     */
    public void complete(Instant at) {
        requireOpen();
        Objects.requireNonNull(at, "at");
        if (startedAt == null) {
            startedAt = at;
        }
        if (at.isBefore(startedAt)) {
            throw new DomainRuleViolationException("An investigation cannot complete before it started.");
        }
        completedAt = at;
        status = InvestigationStatus.COMPLETED;
    }

    /** @throws ConflictException when the investigation is completed */
    public void requireOpen() {
        if (status == InvestigationStatus.COMPLETED) {
            throw new ConflictException("The investigation is completed and can no longer change.");
        }
    }

    public boolean isOpen() {
        return status == InvestigationStatus.OPEN;
    }

    /** Oracle stores '' as NULL: blank optional text is normalized to null on both vendors. */
    private static String optionalText(String value, int max, String field) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String stripped = value.strip();
        if (stripped.length() > max) {
            throw new DomainRuleViolationException("The " + field + " must have at most " + max + " characters.");
        }
        return stripped;
    }

    public UUID getTicketId() {
        return ticketId;
    }

    public UUID getCycleId() {
        return cycleId;
    }

    public UUID getAnalystId() {
        return analystId;
    }

    public String getTitle() {
        return title;
    }

    public InvestigationStatus getStatus() {
        return status;
    }

    public String getSymptoms() {
        return symptoms;
    }

    public String getNotes() {
        return notes;
    }

    public String getFindings() {
        return findings;
    }

    public String getRootCause() {
        return rootCause;
    }

    public String getActionsTaken() {
        return actionsTaken;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }
}
