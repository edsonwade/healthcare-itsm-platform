package com.itsupport.commandcenter.analytics.application;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Stored results of closed weeks or months and where they are heading.
 *
 * @param period    WEEK or MONTH
 * @param from      first day covered
 * @param to        last day covered, included
 * @param timeZone  zone the periods begin and end in
 * @param analystId {@code null} for all analysts together
 * @param points    oldest first; a period without a snapshot has none
 */
public record PerformanceTrendView(String period, LocalDate from, LocalDate to, String timeZone, UUID analystId,
        Directions directions, List<Point> points) {

    /**
     * RISING, FALLING, STABLE or UNKNOWN (fewer than two values), for the values themselves: a falling
     * resolution time or reopening rate is an improvement.
     *
     * @param slaComponent   falls with every breach, also those nobody has resolved yet
     * @param resolutionTime median resolution time
     */
    public record Directions(String overallScore, String slaCompliance, String slaComponent, String resolutionTime,
            String reopening) {
    }

    /**
     * One period. Percentages, times and components are {@code null} when it had no data for them.
     *
     * @param to            last day, included
     * @param configVersion version of the weights the score was computed with
     */
    public record Point(LocalDate from, LocalDate to, int configVersion, BigDecimal overallScore,
            Components components, int resolutions, int reopenedTickets, int breaches, BigDecimal slaCompliancePct,
            BigDecimal firstTimeResolutionPct, BigDecimal reopenedPct, Long averageSeconds, Long medianSeconds,
            Instant computedAt) {
    }

    /** The score components, 0 to 100. */
    public record Components(BigDecimal sla, BigDecimal resolution, BigDecimal quality, BigDecimal effectiveness,
            BigDecimal workload) {
    }
}
