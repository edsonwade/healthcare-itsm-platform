package com.itsupport.commandcenter.resolution.domain;

import com.itsupport.commandcenter.shared.error.DomainRuleViolationException;
import com.itsupport.commandcenter.shared.persistence.CreationAuditedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * The resolution of one cycle ({@code ticket_resolutions}). Never updated and never deleted
 * (DATABASE_ARCHITECTURE.md: "never updated; corrections = new row with supersedes_id"): the entity
 * is {@link Immutable}, has no mutator, and a correction is a new row that points to the row it
 * replaces. The correction keeps the cycle, the resolution instant, the resolver and the measured
 * durations and SLA outcome; only the text changes, and its author is the row's {@code created_by}.
 */
@Entity
@Immutable
@Table(name = "ticket_resolutions")
public class Resolution extends CreationAuditedEntity {

    public static final int SUMMARY_MAX = 2_000;
    public static final int TEXT_MAX = 20_000;
    public static final int ACTOR_MAX = 100;

    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "cycle_id", nullable = false, updatable = false)
    private UUID cycleId;

    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "ticket_id", nullable = false, updatable = false)
    private UUID ticketId;

    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "analyst_id", updatable = false)
    private UUID analystId;

    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "supersedes_id", updatable = false)
    private UUID supersedesId;

    @Column(name = "resolved_at", nullable = false, updatable = false)
    private Instant resolvedAt;

    @Column(name = "resolved_by", nullable = false, updatable = false, length = ACTOR_MAX)
    private String resolvedBy;

    @Column(name = "summary", nullable = false, updatable = false, length = SUMMARY_MAX)
    private String summary;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "root_cause", updatable = false)
    private String rootCause;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "solution", updatable = false)
    private String solution;

    @Column(name = "calendar_seconds", nullable = false, updatable = false)
    private long calendarSeconds;

    @Column(name = "business_seconds", updatable = false)
    private Long businessSeconds;

    @Enumerated(EnumType.STRING)
    @Column(name = "sla_outcome", nullable = false, updatable = false, length = 30)
    private SlaOutcome slaOutcome;

    /** For JPA only. */
    protected Resolution() {
    }

    private Resolution(UUID id, UUID cycleId, UUID ticketId, UUID analystId, UUID supersedesId, Instant resolvedAt,
            String resolvedBy, ResolutionText text, ResolutionMeasure measure) {
        super(id);
        this.cycleId = Objects.requireNonNull(cycleId, "cycleId");
        this.ticketId = Objects.requireNonNull(ticketId, "ticketId");
        this.analystId = analystId;
        this.supersedesId = supersedesId;
        this.resolvedAt = Objects.requireNonNull(resolvedAt, "resolvedAt");
        this.resolvedBy = requiredText(resolvedBy, ACTOR_MAX, "resolver");
        Objects.requireNonNull(text, "text");
        this.summary = requiredText(text.summary(), SUMMARY_MAX, "summary");
        this.rootCause = optionalText(text.rootCause(), TEXT_MAX, "root cause");
        this.solution = optionalText(text.solution(), TEXT_MAX, "solution");
        Objects.requireNonNull(measure, "measure");
        this.calendarSeconds = measure.calendarSeconds();
        this.businessSeconds = measure.slaSeconds();
        this.slaOutcome = measure.outcome();
    }

    /**
     * Records the resolution of a cycle.
     *
     * @throws DomainRuleViolationException when the summary is missing or a text is too long
     */
    public static Resolution record(UUID id, UUID cycleId, UUID ticketId, UUID analystId, Instant resolvedAt,
            String resolvedBy, ResolutionText text, ResolutionMeasure measure) {
        return new Resolution(id, cycleId, ticketId, analystId, null, resolvedAt, resolvedBy, text, measure);
    }

    /**
     * A new row that supersedes this one with corrected text. This row is left as it is.
     *
     * @throws DomainRuleViolationException when the summary is missing or a text is too long
     */
    public Resolution correctedBy(UUID id, ResolutionText text) {
        return new Resolution(id, cycleId, ticketId, analystId, getId(), resolvedAt, resolvedBy, text,
                new ResolutionMeasure(calendarSeconds, businessSeconds, slaOutcome));
    }

    public boolean isCorrection() {
        return supersedesId != null;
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

    private static String requiredText(String value, int max, String field) {
        String text = optionalText(value, max, field);
        if (text == null) {
            throw new DomainRuleViolationException("The " + field + " of a resolution is required.");
        }
        return text;
    }

    public UUID getCycleId() {
        return cycleId;
    }

    public UUID getTicketId() {
        return ticketId;
    }

    public UUID getAnalystId() {
        return analystId;
    }

    public UUID getSupersedesId() {
        return supersedesId;
    }

    public Instant getResolvedAt() {
        return resolvedAt;
    }

    public String getResolvedBy() {
        return resolvedBy;
    }

    public String getSummary() {
        return summary;
    }

    public String getRootCause() {
        return rootCause;
    }

    public String getSolution() {
        return solution;
    }

    public long getCalendarSeconds() {
        return calendarSeconds;
    }

    public Long getBusinessSeconds() {
        return businessSeconds;
    }

    public SlaOutcome getSlaOutcome() {
        return slaOutcome;
    }
}
