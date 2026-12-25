package com.itsupport.commandcenter.analytics.domain;

import java.math.BigDecimal;
import java.util.List;

/**
 * A score from 0 to 100 and how it came about.
 *
 * @param overall {@code null} when none of the weighted components could be measured
 * @param parts   one for each {@link ScoreComponent}, in its order
 */
public record PerformanceScore(BigDecimal overall, List<Part> parts) {

    public PerformanceScore {
        parts = List.copyOf(parts);
    }

    /**
     * One component.
     *
     * @param weight       the configured weight
     * @param value        0 to 100, {@code null} when the period has no data for it
     * @param contribution points it adds to the overall score, {@code null} without a value. Rounded on
     *                     its own, so the contributions may differ from the overall score by some hundredths
     */
    public record Part(ScoreComponent component, BigDecimal weight, BigDecimal value, BigDecimal contribution) {
    }

    public Part part(ScoreComponent component) {
        return parts.get(component.ordinal());
    }
}
