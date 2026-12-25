package com.itsupport.commandcenter.analytics.application;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * The figures of Doc §3.11 for one period, and the score made of them. Percentages have two decimals
 * and are {@code null} when there is nothing to divide by.
 *
 * @param from     first day
 * @param to       last day, included; never after today unless the whole period is
 * @param timeZone zone the days were read in
 * @param score    {@code null} until the owner publishes weights
 */
public record PerformanceView(LocalDate from, LocalDate to, String timeZone, Resolution resolution, Sla sla,
        Quality quality, Workload workload, Score score) {

    /**
     * Resolutions of the period. A ticket resolved again after a reopening has one for each cycle.
     *
     * @param averageSeconds elapsed time from the start of the cycle, as are the other two
     */
    public record Resolution(long ticketsResolved, long resolutions, Long averageSeconds, Long medianSeconds,
            Long fastestSeconds, long withinSla, long outsideSla) {
    }

    /**
     * @param compliancePct         resolved within the SLA / resolved with an SLA
     * @param breaches              cycles that passed their target in the period, resolved since or not
     * @param openBreached          open tickets past their target now
     * @param openApproaching       open tickets near their target now (APPROACHING or CRITICAL)
     * @param averageConsumptionPct mean of time used / target over the resolved cycles; 100 is the target
     */
    public record Sla(BigDecimal compliancePct, long breaches, long openBreached, long openApproaching,
            BigDecimal averageConsumptionPct, List<PriorityCompliance> byPriority) {
    }

    public record PriorityCompliance(String priority, long withinSla, long outsideSla, BigDecimal compliancePct) {
    }

    /**
     * @param reopenedTickets        tickets reopened in the period
     * @param reopenedPct            their share of the tickets resolved or reopened in the period
     * @param repeatedIncidents      tickets received with the same subject as another one of the period
     * @param effectivenessPct       resolutions not undone by a reopening before the period ended
     * @param firstTimeResolutionPct the same for tickets that had never been reopened before
     */
    public record Quality(long reopenedTickets, BigDecimal reopenedPct, long repeatedIncidents,
            BigDecimal effectivenessPct, BigDecimal firstTimeResolutionPct) {
    }

    /**
     * The first three describe this moment, whatever the period.
     *
     * @param assigned           open tickets
     * @param resolvedPerWeek    resolutions of each week (from Monday) the period touches, zeros included
     * @param resolvedPerMonth   the same for months
     */
    public record Workload(long assigned, long underInvestigation, long waiting, List<PeriodCount> resolvedPerWeek,
            List<PeriodCount> resolvedPerMonth) {
    }

    public record PeriodCount(LocalDate start, long count) {
    }

    /**
     * @param configVersion version of the weights used
     * @param overall       0 to 100, {@code null} when nothing could be measured
     * @param breakdown     every component, in a fixed order
     */
    public record Score(int configVersion, BigDecimal overall, List<ScorePart> breakdown) {
    }

    /**
     * @param component    SLA, RESOLUTION, QUALITY, EFFECTIVENESS or WORKLOAD
     * @param value        0 to 100, {@code null} when the period has no data for it; its weight is then
     *                     shared among the others
     * @param contribution points it adds to the overall score
     */
    public record ScorePart(String component, BigDecimal weight, BigDecimal value, BigDecimal contribution) {
    }
}
