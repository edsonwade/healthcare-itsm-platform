package com.itsupport.commandcenter.analytics.domain;

import java.math.BigDecimal;

/**
 * What a snapshot keeps besides the score. Percentages and times are {@code null} when the period had
 * nothing to measure.
 *
 * @param resolved       resolutions of the period
 * @param reopened       tickets reopened in it
 * @param breached       cycles that passed their SLA target in it
 * @param averageSeconds elapsed time of its resolutions, as is {@code medianSeconds}
 */
public record SnapshotFigures(int resolved, int reopened, int breached, BigDecimal slaCompliancePct,
        BigDecimal firstTimeResolutionPct, BigDecimal reopenedPct, Long averageSeconds, Long medianSeconds) {
}
