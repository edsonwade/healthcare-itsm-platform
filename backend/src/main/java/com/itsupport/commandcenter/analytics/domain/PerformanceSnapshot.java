package com.itsupport.commandcenter.analytics.domain;

import com.itsupport.commandcenter.shared.error.InvalidArgumentException;
import com.itsupport.commandcenter.shared.persistence.CreationAuditedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * The result of a closed week or month (table {@code performance_snapshots}, ADR-016), with the
 * weights version it was computed with. Append-only: nothing changes a snapshot once written, neither
 * new weights nor later changes to the tickets.
 */
@Entity
@Immutable
@Table(name = "performance_snapshots")
public class PerformanceSnapshot extends CreationAuditedEntity {

    /** {@code null} for all analysts together. */
    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "analyst_id", updatable = false)
    private UUID analystId;

    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "score_config_id", nullable = false, updatable = false)
    private UUID scoreConfigId;

    @Enumerated(EnumType.STRING)
    @Column(name = "period_type", nullable = false, updatable = false, length = 30)
    private SnapshotPeriodType periodType;

    @Column(name = "period_start", nullable = false, updatable = false)
    private LocalDate periodStart;

    /** The day after the last one. */
    @Column(name = "period_end", nullable = false, updatable = false)
    private LocalDate periodEnd;

    @Column(name = "resolved_count", nullable = false, updatable = false)
    private int resolvedCount;

    @Column(name = "reopened_count", nullable = false, updatable = false)
    private int reopenedCount;

    @Column(name = "breached_count", nullable = false, updatable = false)
    private int breachedCount;

    @Column(name = "sla_compliance_pct", updatable = false, precision = 5, scale = 2)
    private BigDecimal slaCompliancePct;

    @Column(name = "first_time_fix_pct", updatable = false, precision = 5, scale = 2)
    private BigDecimal firstTimeFixPct;

    @Column(name = "reopen_rate_pct", updatable = false, precision = 5, scale = 2)
    private BigDecimal reopenRatePct;

    @Column(name = "avg_resolution_seconds", updatable = false)
    private Long avgResolutionSeconds;

    @Column(name = "median_resolution_seconds", updatable = false)
    private Long medianResolutionSeconds;

    @Column(name = "sla_component", updatable = false, precision = 5, scale = 2)
    private BigDecimal slaComponent;

    @Column(name = "resolution_component", updatable = false, precision = 5, scale = 2)
    private BigDecimal resolutionComponent;

    @Column(name = "quality_component", updatable = false, precision = 5, scale = 2)
    private BigDecimal qualityComponent;

    @Column(name = "effectiveness_component", updatable = false, precision = 5, scale = 2)
    private BigDecimal effectivenessComponent;

    @Column(name = "workload_component", updatable = false, precision = 5, scale = 2)
    private BigDecimal workloadComponent;

    @Column(name = "overall_score", nullable = false, updatable = false, precision = 5, scale = 2)
    private BigDecimal overallScore;

    @Column(name = "computed_at", nullable = false, updatable = false)
    private Instant computedAt;

    /** For JPA only. */
    protected PerformanceSnapshot() {
    }

    private PerformanceSnapshot(UUID id, UUID analystId, UUID scoreConfigId, SnapshotPeriodType periodType,
            LocalDate periodStart, SnapshotFigures figures, BigDecimal overallScore,
            Map<ScoreComponent, BigDecimal> components, Instant computedAt) {
        super(id);
        this.analystId = analystId;
        this.scoreConfigId = Objects.requireNonNull(scoreConfigId, "scoreConfigId");
        this.periodType = periodType;
        this.periodStart = periodStart;
        this.periodEnd = periodType.plus(periodStart, 1);
        this.resolvedCount = figures.resolved();
        this.reopenedCount = figures.reopened();
        this.breachedCount = figures.breached();
        this.slaCompliancePct = figures.slaCompliancePct();
        this.firstTimeFixPct = figures.firstTimeResolutionPct();
        this.reopenRatePct = figures.reopenedPct();
        this.avgResolutionSeconds = figures.averageSeconds();
        this.medianResolutionSeconds = figures.medianSeconds();
        this.slaComponent = components.get(ScoreComponent.SLA);
        this.resolutionComponent = components.get(ScoreComponent.RESOLUTION);
        this.qualityComponent = components.get(ScoreComponent.QUALITY);
        this.effectivenessComponent = components.get(ScoreComponent.EFFECTIVENESS);
        this.workloadComponent = components.get(ScoreComponent.WORKLOAD);
        this.overallScore = Objects.requireNonNull(overallScore, "overallScore");
        this.computedAt = Objects.requireNonNull(computedAt, "computedAt");
    }

    /**
     * @param analystId   {@code null} for all analysts together
     * @param periodStart first day of a {@code periodType} period
     * @param components  0 to 100 each; one the period had no data for is absent or {@code null}
     */
    public static PerformanceSnapshot create(UUID id, UUID analystId, UUID scoreConfigId,
            SnapshotPeriodType periodType, LocalDate periodStart, SnapshotFigures figures, BigDecimal overallScore,
            Map<ScoreComponent, BigDecimal> components, Instant computedAt) {
        if (!periodType.startOf(periodStart).equals(periodStart)) {
            throw new InvalidArgumentException("performance.snapshot.period-start", periodStart, periodType);
        }
        return new PerformanceSnapshot(id, analystId, scoreConfigId, periodType, periodStart, figures, overallScore,
                components, computedAt);
    }

    public UUID getAnalystId() {
        return analystId;
    }

    public UUID getScoreConfigId() {
        return scoreConfigId;
    }

    public SnapshotPeriodType getPeriodType() {
        return periodType;
    }

    public LocalDate getPeriodStart() {
        return periodStart;
    }

    /** The day after the last one. */
    public LocalDate getPeriodEnd() {
        return periodEnd;
    }

    public SnapshotFigures figures() {
        return new SnapshotFigures(resolvedCount, reopenedCount, breachedCount, slaCompliancePct, firstTimeFixPct,
                reopenRatePct, avgResolutionSeconds, medianResolutionSeconds);
    }

    /** 0 to 100, {@code null} when the period had no data for it. */
    public BigDecimal component(ScoreComponent component) {
        return switch (component) {
            case SLA -> slaComponent;
            case RESOLUTION -> resolutionComponent;
            case QUALITY -> qualityComponent;
            case EFFECTIVENESS -> effectivenessComponent;
            case WORKLOAD -> workloadComponent;
        };
    }

    public BigDecimal getOverallScore() {
        return overallScore;
    }

    public Instant getComputedAt() {
        return computedAt;
    }
}
