package com.itsupport.commandcenter.analytics.domain;

import com.itsupport.commandcenter.analytics.domain.PerformanceScore.Part;
import com.itsupport.commandcenter.analytics.domain.ScoreInputs.SlaTally;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The performance score (ADR-016, SLA_ARCHITECTURE.md §9): {@code Σ weight × component}, every
 * component from 0 to 100.
 *
 * <ul>
 *   <li>SLA: met / (met + breached) × 100, each cycle counted with the weight of its priority.
 *   <li>Resolution: 100 while the median cycle takes no longer than its SLA target, then
 *       target / time × 100 (twice the target gives 50).
 *   <li>Quality: 100 − share of the period's tickets that were reopened in it.
 *   <li>Effectiveness: first-time resolutions / resolutions × 100.
 *   <li>Workload: resolutions / baseline × 100, at most 100.
 * </ul>
 *
 * <p>A component without data has no value. It is not guessed: the weights of the others are scaled
 * up to 1 in proportion.
 */
public final class ScoreCalculator {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    private static final int SCALE = 2;
    private static final int RATIO_SCALE = 6;

    private ScoreCalculator() {
    }

    public static PerformanceScore score(ScoreInputs inputs, ScoreWeights weights) {
        Map<ScoreComponent, BigDecimal> values = new EnumMap<>(ScoreComponent.class);
        values.put(ScoreComponent.SLA, sla(inputs, weights.priorities()));
        values.put(ScoreComponent.RESOLUTION, resolution(inputs));
        values.put(ScoreComponent.QUALITY, quality(inputs));
        values.put(ScoreComponent.EFFECTIVENESS, percent(inputs.firstTimeResolutions(), inputs.resolutions()));
        values.put(ScoreComponent.WORKLOAD, workload(inputs));

        BigDecimal measuredWeight = BigDecimal.ZERO;
        BigDecimal weighted = BigDecimal.ZERO;
        for (ScoreComponent component : ScoreComponent.values()) {
            BigDecimal value = values.get(component);
            if (value != null) {
                measuredWeight = measuredWeight.add(weights.of(component));
                weighted = weighted.add(weights.of(component).multiply(value));
            }
        }
        boolean measured = measuredWeight.signum() > 0;
        List<Part> parts = new ArrayList<>();
        for (ScoreComponent component : ScoreComponent.values()) {
            BigDecimal weight = weights.of(component);
            BigDecimal value = values.get(component);
            parts.add(new Part(component, weight, value, value == null || !measured ? null
                    : weight.multiply(value).divide(measuredWeight, SCALE, RoundingMode.HALF_UP)));
        }
        return new PerformanceScore(
                measured ? weighted.divide(measuredWeight, SCALE, RoundingMode.HALF_UP) : null, parts);
    }

    /** Average of the earlier periods in which something was resolved, {@code null} when there is none. */
    public static BigDecimal baseline(List<Long> earlierResolutions) {
        List<Long> active = earlierResolutions.stream().filter(count -> count > 0).toList();
        if (active.isEmpty()) {
            return null;
        }
        long total = active.stream().mapToLong(Long::longValue).sum();
        return BigDecimal.valueOf(total).divide(BigDecimal.valueOf(active.size()), RATIO_SCALE, RoundingMode.HALF_UP);
    }

    /** {@code part / whole × 100} with two decimals, {@code null} when {@code whole} is 0. */
    public static BigDecimal percent(long part, long whole) {
        return whole == 0 ? null : HUNDRED.multiply(BigDecimal.valueOf(part))
                .divide(BigDecimal.valueOf(whole), SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal sla(ScoreInputs inputs, PriorityWeights priorities) {
        long met = 0;
        long all = 0;
        for (Map.Entry<String, SlaTally> entry : inputs.slaByPriority().entrySet()) {
            long weight = priorities.of(entry.getKey());
            SlaTally tally = entry.getValue();
            met += weight * tally.met();
            all += weight * (tally.met() + tally.breached());
        }
        return percent(met, all);
    }

    private static BigDecimal resolution(ScoreInputs inputs) {
        List<BigDecimal> sorted = inputs.consumptionRatios().stream().sorted().toList();
        if (sorted.isEmpty()) {
            return null;
        }
        int middle = sorted.size() / 2;
        BigDecimal median = sorted.size() % 2 == 1 ? sorted.get(middle)
                : sorted.get(middle - 1).add(sorted.get(middle))
                        .divide(BigDecimal.valueOf(2), RATIO_SCALE + 1, RoundingMode.HALF_UP);
        return HUNDRED.divide(median.max(BigDecimal.ONE), SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal quality(ScoreInputs inputs) {
        BigDecimal reopened = percent(inputs.reopenedTickets(), inputs.activeTickets());
        return reopened == null ? null : HUNDRED.subtract(reopened);
    }

    private static BigDecimal workload(ScoreInputs inputs) {
        if (inputs.baselineResolutions() == null || !inputs.hasActivity()) {
            return null;
        }
        return HUNDRED.multiply(BigDecimal.valueOf(inputs.resolutions()))
                .divide(inputs.baselineResolutions(), SCALE, RoundingMode.HALF_UP).min(HUNDRED);
    }
}
