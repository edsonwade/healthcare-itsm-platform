package com.itsupport.commandcenter.analytics.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** TASK-042 AC-1: weights are accepted only when they add up to exactly 1 (ADR-016). */
class ScoreWeightsTest {

    private static final PriorityWeights PRIORITIES = new PriorityWeights(5, 4, 3, 2, 1);

    @ParameterizedTest
    @CsvSource({"0.3,0.2,0.2,0.2,0.1", "1,0,0,0,0", "0.3333,0.3333,0.3334,0,0", "0.20000,0.2,0.2,0.2,0.2"})
    void shouldAcceptWeightsThatAddUpToOne(String sla, String resolution, String quality, String effectiveness,
            String workload) {
        ScoreWeights weights = weights(sla, resolution, quality, effectiveness, workload);

        assertThat(weights.of(ScoreComponent.SLA)).isEqualByComparingTo(sla);
        assertThat(weights.of(ScoreComponent.WORKLOAD)).isEqualByComparingTo(workload);
    }

    @ParameterizedTest
    @CsvSource({"0.3,0.2,0.2,0.2,0.2", "0.3,0.2,0.2,0.2,0.0999", "0,0,0,0,0", "0.3333,0.3333,0.3333,0,0"})
    void shouldRejectWeightsThatDoNotAddUpToOne(String sla, String resolution, String quality, String effectiveness,
            String workload) {
        assertThatThrownBy(() -> weights(sla, resolution, quality, effectiveness, workload))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("add up to 1");
    }

    @Test
    void shouldRejectWeightsOutOfRangeOrTooPreciseToStore() {
        assertThatThrownBy(() -> weights("1.2", "-0.2", "0", "0", "0"))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("between 0 and 1");
        assertThatThrownBy(() -> weights("0.33333", "0.66667", "0", "0", "0"))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("4 decimals");
        assertThatThrownBy(() -> new ScoreWeights(null, BigDecimal.ONE, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, PRIORITIES)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void shouldRejectPriorityWeightsThatAreNegativeOrAllZero() {
        assertThatThrownBy(() -> new PriorityWeights(5, 4, 3, 2, -1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PriorityWeights(0, 0, 0, 0, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> PRIORITIES.of("P6")).isInstanceOf(IllegalArgumentException.class);
        assertThat(PRIORITIES.of("P1")).isEqualTo(5);
        assertThat(PRIORITIES.of("P5")).isEqualTo(1);
    }

    private static ScoreWeights weights(String sla, String resolution, String quality, String effectiveness,
            String workload) {
        return new ScoreWeights(new BigDecimal(sla), new BigDecimal(resolution), new BigDecimal(quality),
                new BigDecimal(effectiveness), new BigDecimal(workload), PRIORITIES);
    }
}
