package com.itsupport.commandcenter.analytics.application;

import com.itsupport.commandcenter.analytics.domain.PerformanceScoreConfig;
import com.itsupport.commandcenter.analytics.domain.ScoreWeights;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** One version of the score weights. */
public record ScoreConfigView(UUID id, int configVersion, BigDecimal slaWeight, BigDecimal resolutionWeight,
        BigDecimal qualityWeight, BigDecimal effectivenessWeight, BigDecimal workloadWeight, int p1Weight,
        int p2Weight, int p3Weight, int p4Weight, int p5Weight, Instant effectiveFrom, boolean active) {

    static ScoreConfigView of(PerformanceScoreConfig config) {
        ScoreWeights weights = config.weights();
        return new ScoreConfigView(config.getId(), config.getConfigVersion(), weights.sla(), weights.resolution(),
                weights.quality(), weights.effectiveness(), weights.workload(), weights.priorities().p1(),
                weights.priorities().p2(), weights.priorities().p3(), weights.priorities().p4(),
                weights.priorities().p5(), config.getEffectiveFrom(), config.isActive());
    }
}
