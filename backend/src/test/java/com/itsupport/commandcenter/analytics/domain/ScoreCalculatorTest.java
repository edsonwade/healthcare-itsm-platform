package com.itsupport.commandcenter.analytics.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.itsupport.commandcenter.analytics.domain.PerformanceScore.Part;
import com.itsupport.commandcenter.analytics.domain.ScoreInputs.SlaTally;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** TASK-042: the score of ADR-016 / SLA_ARCHITECTURE.md §9, worked out by hand in each test. */
class ScoreCalculatorTest {

    private static final ScoreWeights WEIGHTS = weights("0.3", "0.2", "0.2", "0.2", "0.1");

    // ---------------------------------------------------------------- breakdown

    @Test
    void shouldReturnTheWeightedSumWithItsBreakdown() {
        ScoreInputs inputs = new ScoreInputs(Map.of("P1", new SlaTally(1, 1), "P5", new SlaTally(5, 0)),
                List.of(new BigDecimal("0.5"), new BigDecimal("1.25"), new BigDecimal("3")), 10, 1, 8, 6,
                new BigDecimal("10"));

        PerformanceScore score = ScoreCalculator.score(inputs, WEIGHTS);

        // SLA: P1 weighs 5, P5 weighs 1: (5 + 5) / (5 + 5 + 5). Resolution: 100 / 1.25.
        // Quality: 100 - 1/10. Effectiveness: 6/8. Workload: 8/10.
        assertThat(score.parts()).containsExactly(
                part(ScoreComponent.SLA, "0.3", "66.67", "20.00"),
                part(ScoreComponent.RESOLUTION, "0.2", "80.00", "16.00"),
                part(ScoreComponent.QUALITY, "0.2", "90.00", "18.00"),
                part(ScoreComponent.EFFECTIVENESS, "0.2", "75.00", "15.00"),
                part(ScoreComponent.WORKLOAD, "0.1", "80.00", "8.00"));
        assertThat(score.overall()).isEqualByComparingTo("77.00");
    }

    @Test
    void shouldShareTheWeightOfAComponentWithoutDataAmongTheOthers() {
        // No SLA policy and no earlier period: quality 100, effectiveness 50, each worth half.
        ScoreInputs inputs = new ScoreInputs(Map.of(), List.of(), 2, 0, 2, 1, null);

        PerformanceScore score = ScoreCalculator.score(inputs, WEIGHTS);

        assertThat(score.part(ScoreComponent.SLA)).isEqualTo(part(ScoreComponent.SLA, "0.3", null, null));
        assertThat(score.part(ScoreComponent.QUALITY).contribution()).isEqualByComparingTo("50.00");
        assertThat(score.part(ScoreComponent.EFFECTIVENESS).contribution()).isEqualByComparingTo("25.00");
        assertThat(score.overall()).isEqualByComparingTo("75.00");
    }

    @Test
    void shouldGiveNoScoreWithoutActivityOrWithoutWeightOnWhatWasMeasured() {
        ScoreInputs idle = new ScoreInputs(Map.of(), List.of(), 0, 0, 0, 0, new BigDecimal("4"));
        assertThat(ScoreCalculator.score(idle, WEIGHTS).overall()).isNull();
        assertThat(ScoreCalculator.score(idle, WEIGHTS).parts()).hasSize(5).allSatisfy(part ->
                assertThat(part.value()).isNull());

        ScoreInputs noSla = new ScoreInputs(Map.of(), List.of(), 1, 0, 1, 1, null);
        assertThat(ScoreCalculator.score(noSla, weights("1", "0", "0", "0", "0")).overall()).isNull();
    }

    @Test
    void shouldStayBetweenZeroAndOneHundred() {
        ScoreInputs best = new ScoreInputs(Map.of("P1", new SlaTally(9, 0)), List.of(BigDecimal.ZERO), 9, 0, 9, 9,
                new BigDecimal("2"));
        ScoreInputs worst = new ScoreInputs(Map.of("P1", new SlaTally(0, 3)), List.of(), 3, 3, 0, 0,
                new BigDecimal("2"));

        assertThat(ScoreCalculator.score(best, WEIGHTS).overall()).isEqualByComparingTo("100");
        assertThat(ScoreCalculator.score(worst, WEIGHTS).overall()).isEqualByComparingTo("0");
    }

    // ---------------------------------------------------------------- SLA component

    @Test
    void shouldLowerTheSlaComponentAndTheScoreWithEveryBreach() {
        List<BigDecimal> components = new ArrayList<>();
        List<BigDecimal> overall = new ArrayList<>();
        for (int breaches = 0; breaches <= 4; breaches++) {
            PerformanceScore score = ScoreCalculator.score(resolvedWithBreaches(breaches), WEIGHTS);
            components.add(score.part(ScoreComponent.SLA).value());
            overall.add(score.overall());
        }

        for (int i = 1; i < components.size(); i++) {
            assertThat(components.get(i)).isLessThan(components.get(i - 1));
            assertThat(overall.get(i)).isLessThan(overall.get(i - 1));
        }
        assertThat(PerformanceTrend.of(components)).isEqualTo(PerformanceTrend.FALLING);
        assertThat(PerformanceTrend.of(overall)).isEqualTo(PerformanceTrend.FALLING);
        assertThat(PerformanceTrend.of(overall.reversed())).isEqualTo(PerformanceTrend.RISING);
    }

    @Test
    void shouldLowerTheSlaComponentMoreForABreachOfAHigherPriority() {
        BigDecimal p1 = sla(Map.of("P1", new SlaTally(1, 1), "P5", new SlaTally(1, 0)));
        BigDecimal p5 = sla(Map.of("P1", new SlaTally(1, 0), "P5", new SlaTally(1, 1)));

        assertThat(p1).isEqualByComparingTo("54.55");
        assertThat(p5).isEqualByComparingTo("85.71");
    }

    @Test
    void shouldLeaveOutPrioritiesWeighingNothing() {
        ScoreWeights onlyP1 = new ScoreWeights(new BigDecimal("1"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, new PriorityWeights(1, 0, 0, 0, 0));
        ScoreInputs p5Only = new ScoreInputs(Map.of("P5", new SlaTally(1, 1)), List.of(), 1, 0, 1, 1, null);

        assertThat(ScoreCalculator.score(p5Only, onlyP1).part(ScoreComponent.SLA).value()).isNull();
    }

    // ---------------------------------------------------------------- resolution and workload

    @Test
    void shouldCapTheResolutionTimeIndexAtTheTarget() {
        assertThat(resolution("0.2")).isEqualByComparingTo("100");
        assertThat(resolution("1")).isEqualByComparingTo("100");
        assertThat(resolution("2")).isEqualByComparingTo("50");
        // Median of an even number of cycles: (1 + 3) / 2.
        assertThat(resolution("3", "1")).isEqualByComparingTo("50");
    }

    @Test
    void shouldTakeTheBaselineFromTheEarlierPeriodsWithResolutions() {
        assertThat(ScoreCalculator.baseline(List.of(4L, 0L, 8L, 0L))).isEqualByComparingTo("6");
        assertThat(ScoreCalculator.baseline(List.of(0L, 0L))).isNull();
        assertThat(ScoreCalculator.baseline(List.of())).isNull();
    }

    // ---------------------------------------------------------------- helpers

    /** Ten P3 cycles, of which some breached; everything else is the same. */
    private static ScoreInputs resolvedWithBreaches(int breaches) {
        return new ScoreInputs(Map.of("P3", new SlaTally(10 - breaches, breaches)), List.of(BigDecimal.ONE), 10, 0, 10,
                10, new BigDecimal("10"));
    }

    private static BigDecimal sla(Map<String, SlaTally> tallies) {
        return ScoreCalculator.score(new ScoreInputs(tallies, List.of(), 2, 0, 2, 2, null), WEIGHTS)
                .part(ScoreComponent.SLA).value();
    }

    private static BigDecimal resolution(String... ratios) {
        List<BigDecimal> values = java.util.Arrays.stream(ratios).map(BigDecimal::new).toList();
        return ScoreCalculator.score(new ScoreInputs(Map.of(), values, 1, 0, 1, 1, null), WEIGHTS)
                .part(ScoreComponent.RESOLUTION).value();
    }

    private static Part part(ScoreComponent component, String weight, String value, String contribution) {
        return new Part(component, new BigDecimal(weight).setScale(4),
                value == null ? null : new BigDecimal(value),
                contribution == null ? null : new BigDecimal(contribution));
    }

    private static ScoreWeights weights(String sla, String resolution, String quality, String effectiveness,
            String workload) {
        return new ScoreWeights(new BigDecimal(sla), new BigDecimal(resolution), new BigDecimal(quality),
                new BigDecimal(effectiveness), new BigDecimal(workload), new PriorityWeights(5, 4, 3, 2, 1));
    }
}
