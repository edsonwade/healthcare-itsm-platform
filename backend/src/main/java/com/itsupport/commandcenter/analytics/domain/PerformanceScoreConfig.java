package com.itsupport.commandcenter.analytics.domain;

import com.itsupport.commandcenter.shared.error.InvalidArgumentException;
import com.itsupport.commandcenter.shared.persistence.CreationAuditedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * One version of the score weights (table {@code performance_score_config}, ADR-016). A change is a
 * new row and the previous version is only deactivated, so a past snapshot keeps the weights it was
 * computed with. At most one version is active ({@code uk_score_config_active}).
 */
@Entity
@Table(name = "performance_score_config")
public class PerformanceScoreConfig extends CreationAuditedEntity {

    @Column(name = "config_version", nullable = false, updatable = false)
    private int configVersion;

    @Column(name = "sla_weight", nullable = false, updatable = false, precision = 5, scale = 4)
    private BigDecimal slaWeight;

    @Column(name = "resolution_weight", nullable = false, updatable = false, precision = 5, scale = 4)
    private BigDecimal resolutionWeight;

    @Column(name = "quality_weight", nullable = false, updatable = false, precision = 5, scale = 4)
    private BigDecimal qualityWeight;

    @Column(name = "effectiveness_weight", nullable = false, updatable = false, precision = 5, scale = 4)
    private BigDecimal effectivenessWeight;

    @Column(name = "workload_weight", nullable = false, updatable = false, precision = 5, scale = 4)
    private BigDecimal workloadWeight;

    @Column(name = "p1_weight", nullable = false, updatable = false)
    private int p1Weight;

    @Column(name = "p2_weight", nullable = false, updatable = false)
    private int p2Weight;

    @Column(name = "p3_weight", nullable = false, updatable = false)
    private int p3Weight;

    @Column(name = "p4_weight", nullable = false, updatable = false)
    private int p4Weight;

    @Column(name = "p5_weight", nullable = false, updatable = false)
    private int p5Weight;

    @Column(name = "effective_from", nullable = false, updatable = false)
    private Instant effectiveFrom;

    @Column(name = "is_active", nullable = false)
    private boolean active;

    /** For JPA only. */
    protected PerformanceScoreConfig() {
    }

    private PerformanceScoreConfig(UUID id, int configVersion, ScoreWeights weights, Instant effectiveFrom) {
        super(id);
        this.configVersion = configVersion;
        this.slaWeight = weights.sla();
        this.resolutionWeight = weights.resolution();
        this.qualityWeight = weights.quality();
        this.effectivenessWeight = weights.effectiveness();
        this.workloadWeight = weights.workload();
        this.p1Weight = weights.priorities().p1();
        this.p2Weight = weights.priorities().p2();
        this.p3Weight = weights.priorities().p3();
        this.p4Weight = weights.priorities().p4();
        this.p5Weight = weights.priorities().p5();
        this.effectiveFrom = Objects.requireNonNull(effectiveFrom, "effectiveFrom");
        this.active = true;
    }

    /** A new, active version; {@code configVersion} counts from 1. */
    public static PerformanceScoreConfig create(UUID id, int configVersion, ScoreWeights weights,
            Instant effectiveFrom) {
        Objects.requireNonNull(weights, "weights");
        if (configVersion < 1) {
            throw new InvalidArgumentException("score-config.version.invalid");
        }
        return new PerformanceScoreConfig(id, configVersion, weights, effectiveFrom);
    }

    /** Retires this version; it stays readable for the snapshots that use it. */
    public void deactivate() {
        this.active = false;
    }

    public ScoreWeights weights() {
        return new ScoreWeights(slaWeight, resolutionWeight, qualityWeight, effectivenessWeight, workloadWeight,
                new PriorityWeights(p1Weight, p2Weight, p3Weight, p4Weight, p5Weight));
    }

    public int getConfigVersion() {
        return configVersion;
    }

    public Instant getEffectiveFrom() {
        return effectiveFrom;
    }

    public boolean isActive() {
        return active;
    }
}
