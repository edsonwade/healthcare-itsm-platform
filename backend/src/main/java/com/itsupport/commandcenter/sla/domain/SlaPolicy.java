package com.itsupport.commandcenter.sla.domain;

import com.itsupport.commandcenter.shared.persistence.AuditedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * One version of an SLA policy (table {@code sla_policies}, SLA_ARCHITECTURE.md §2). Versions are
 * immutable: a change is a new row, and the previous version is only deactivated, so a tracking row
 * always keeps the exact terms it started with. At most one active version per (priority,
 * calendar) ({@code uk_sla_policies_active}).
 */
@Entity
@Table(name = "sla_policies")
public class SlaPolicy extends AuditedEntity {

    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "priority_id", nullable = false, updatable = false)
    private UUID priorityId;

    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "calendar_id", updatable = false)
    private UUID calendarId;

    @Enumerated(EnumType.STRING)
    @Column(name = "timing_mode", nullable = false, length = 30, updatable = false)
    private SlaTimingMode timingMode;

    @Column(name = "target_response_seconds", updatable = false)
    private Long targetResponseSeconds;

    @Column(name = "target_resolution_seconds", nullable = false, updatable = false)
    private long targetResolutionSeconds;

    @Column(name = "waiting_pauses_clock", nullable = false, updatable = false)
    private boolean waitingPausesClock;

    @Column(name = "warning_pct", nullable = false, updatable = false)
    private int warningPct;

    @Column(name = "critical_pct", nullable = false, updatable = false)
    private int criticalPct;

    /** Ascending percentages joined by commas, e.g. {@code 50,75,100}; {@code null} when there are none. */
    @Column(name = "escalation_thresholds", length = 100, updatable = false)
    private String escalationThresholds;

    @Column(name = "effective_from", nullable = false, updatable = false)
    private Instant effectiveFrom;

    @Column(name = "is_active", nullable = false)
    private boolean active;

    /** For JPA only. */
    protected SlaPolicy() {
    }

    private SlaPolicy(UUID id, SlaPolicyTerms terms, Instant effectiveFrom) {
        super(id);
        this.priorityId = terms.priorityId();
        this.calendarId = terms.calendarId();
        this.timingMode = terms.timingMode();
        this.targetResponseSeconds = terms.targetResponseSeconds();
        this.targetResolutionSeconds = terms.targetResolutionSeconds();
        this.waitingPausesClock = terms.waitingPausesClock();
        this.warningPct = terms.warningPct();
        this.criticalPct = terms.criticalPct();
        this.escalationThresholds = terms.escalationThresholds().isEmpty() ? null
                : terms.escalationThresholds().stream().map(String::valueOf).collect(Collectors.joining(","));
        this.effectiveFrom = Objects.requireNonNull(effectiveFrom, "effectiveFrom");
        this.active = true;
    }

    /** A new, active version effective from {@code effectiveFrom}. */
    public static SlaPolicy create(UUID id, SlaPolicyTerms terms, Instant effectiveFrom) {
        Objects.requireNonNull(terms, "terms");
        return new SlaPolicy(id, terms, effectiveFrom);
    }

    /** Retires this version; it stays readable for the tracking rows that use it. */
    public void deactivate() {
        this.active = false;
    }

    /** Active and already in effect at {@code at}. */
    public boolean isEffectiveAt(Instant at) {
        return active && !effectiveFrom.isAfter(at);
    }

    public SlaPolicyTerms terms() {
        List<Integer> thresholds = escalationThresholds == null ? List.of()
                : Arrays.stream(escalationThresholds.split(",")).map(Integer::valueOf).toList();
        return new SlaPolicyTerms(priorityId, calendarId, timingMode, targetResponseSeconds, targetResolutionSeconds,
                waitingPausesClock, warningPct, criticalPct, thresholds);
    }

    public UUID getPriorityId() {
        return priorityId;
    }

    public UUID getCalendarId() {
        return calendarId;
    }

    public SlaTimingMode getTimingMode() {
        return timingMode;
    }

    public Instant getEffectiveFrom() {
        return effectiveFrom;
    }

    public boolean isActive() {
        return active;
    }
}
