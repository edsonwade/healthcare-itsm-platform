package com.itsupport.commandcenter.analytics.domain;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;

/**
 * The owner's weights of the score components (ADR-016): each between 0 and 1 with at most four
 * decimals, as stored, and together exactly 1.
 */
public record ScoreWeights(BigDecimal sla, BigDecimal resolution, BigDecimal quality, BigDecimal effectiveness,
        BigDecimal workload, PriorityWeights priorities) {

    /** Decimals of the weight columns. */
    private static final int SCALE = 4;

    public ScoreWeights {
        sla = checked(sla, "SLA");
        resolution = checked(resolution, "resolution");
        quality = checked(quality, "quality");
        effectiveness = checked(effectiveness, "effectiveness");
        workload = checked(workload, "workload");
        Objects.requireNonNull(priorities, "priorities");
        BigDecimal sum = List.of(sla, resolution, quality, effectiveness, workload).stream()
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (sum.compareTo(BigDecimal.ONE) != 0) {
            throw new IllegalArgumentException("The weights must add up to 1; they add up to "
                    + sum.stripTrailingZeros().toPlainString() + ".");
        }
    }

    public BigDecimal of(ScoreComponent component) {
        return switch (component) {
            case SLA -> sla;
            case RESOLUTION -> resolution;
            case QUALITY -> quality;
            case EFFECTIVENESS -> effectiveness;
            case WORKLOAD -> workload;
        };
    }

    private static BigDecimal checked(BigDecimal weight, String name) {
        Objects.requireNonNull(weight, name + " weight");
        if (weight.signum() < 0 || weight.compareTo(BigDecimal.ONE) > 0) {
            throw new IllegalArgumentException("The " + name + " weight must be between 0 and 1.");
        }
        if (weight.stripTrailingZeros().scale() > SCALE) {
            throw new IllegalArgumentException("The " + name + " weight must have at most 4 decimals.");
        }
        return weight.setScale(SCALE);
    }
}
