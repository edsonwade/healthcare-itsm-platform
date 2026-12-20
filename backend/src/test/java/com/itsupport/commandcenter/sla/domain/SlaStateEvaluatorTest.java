package com.itsupport.commandcenter.sla.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** TASK-026: every row of the state table of SLA_ARCHITECTURE.md §5, with its boundaries. */
class SlaStateEvaluatorTest {

    /** Target 1000 s, APPROACHING from 75 %, CRITICAL from 90 %: values chosen by the test, not defaults. */
    static SlaPolicyTerms terms(long target, boolean pauses) {
        return new SlaPolicyTerms(UUID.randomUUID(), null, SlaTimingMode.CALENDAR, null, target, pauses, 75, 90,
                List.of(50, 100));
    }

    private final SlaPolicyTerms policy = terms(1000, true);

    @Test
    void shouldBeNotConfiguredWithoutAPolicy() {
        SlaEvaluation evaluation = SlaStateEvaluator.evaluate(null, 5000, false, false, null);

        assertThat(evaluation.state()).isEqualTo(SlaState.NOT_CONFIGURED);
        assertThat(evaluation.consumedSeconds()).isEqualTo(5000);
        assertThat(evaluation.targetSeconds()).isNull();
        assertThat(evaluation.remainingSeconds()).isNull();
        assertThat(evaluation.consumedPct()).isNull();
        assertThat(evaluation.paused()).isFalse();
        assertThat(SlaStateEvaluator.evaluate(null, 10, true, true, SlaState.NOT_CONFIGURED).state())
                .isEqualTo(SlaState.NOT_CONFIGURED);
    }

    @ParameterizedTest(name = "consumed {0} s of 1000 -> {1}")
    @CsvSource({
        "0,    WITHIN_SLA",
        "749,  WITHIN_SLA",
        "750,  APPROACHING",
        "899,  APPROACHING",
        "900,  CRITICAL",
        "1000, CRITICAL",
        "1001, BREACHED",
        "9999, BREACHED"
    })
    void shouldApplyTheThresholdsOfAnOpenCycle(long consumed, SlaState expected) {
        assertThat(SlaStateEvaluator.evaluate(policy, consumed, false, false, null).state()).isEqualTo(expected);
    }

    @Test
    void shouldKeepExactlyTheTargetWithinTheSlaAndBreachOneSecondLater() {
        assertThat(SlaStateEvaluator.evaluate(policy, 1000, true, false, null).state())
                .isEqualTo(SlaState.RESOLVED_WITHIN_SLA);
        assertThat(SlaStateEvaluator.evaluate(policy, 1001, true, false, null).state())
                .isEqualTo(SlaState.RESOLVED_OUTSIDE_SLA);
        assertThat(SlaStateEvaluator.evaluate(policy, 1000, false, false, null).state()).isNotEqualTo(SlaState.BREACHED);
        assertThat(SlaStateEvaluator.evaluate(policy, 1001, false, false, null).state()).isEqualTo(SlaState.BREACHED);
    }

    @Test
    void shouldResolveWithinOrOutsideRegardlessOfThePreviousState() {
        assertThat(SlaStateEvaluator.evaluate(policy, 10, true, false, SlaState.CRITICAL).state())
                .isEqualTo(SlaState.RESOLVED_WITHIN_SLA);
        assertThat(SlaStateEvaluator.evaluate(policy, 2000, true, true, SlaState.WITHIN_SLA).state())
                .isEqualTo(SlaState.RESOLVED_OUTSIDE_SLA);
        assertThat(SlaStateEvaluator.evaluate(policy, 2000, true, true, SlaState.WITHIN_SLA).paused()).isFalse();
    }

    @Test
    void shouldFreezeTheStateWhilePaused() {
        SlaEvaluation evaluation = SlaStateEvaluator.evaluate(policy, 950, false, true, SlaState.APPROACHING);

        assertThat(evaluation.state()).isEqualTo(SlaState.APPROACHING);
        assertThat(evaluation.paused()).isTrue();
        assertThat(evaluation.consumedSeconds()).isEqualTo(950);
    }

    @Test
    void shouldComputeTheStateWhenPausedWithoutAnOpenPreviousState() {
        assertThat(SlaStateEvaluator.evaluate(policy, 950, false, true, null).state()).isEqualTo(SlaState.CRITICAL);
        assertThat(SlaStateEvaluator.evaluate(policy, 950, false, true, SlaState.NOT_CONFIGURED).state())
                .isEqualTo(SlaState.CRITICAL);
        assertThat(SlaStateEvaluator.evaluate(policy, 950, false, true, SlaState.RESOLVED_WITHIN_SLA).state())
                .isEqualTo(SlaState.CRITICAL);
    }

    @Test
    void shouldReportRemainingTimeAndPercentage() {
        SlaEvaluation within = SlaStateEvaluator.evaluate(policy, 333, false, false, null);
        assertThat(within.targetSeconds()).isEqualTo(1000);
        assertThat(within.remainingSeconds()).isEqualTo(667);
        assertThat(within.consumedPct()).isEqualTo(33);

        SlaEvaluation overdue = SlaStateEvaluator.evaluate(policy, 1250, false, false, null);
        assertThat(overdue.remainingSeconds()).isEqualTo(-250);
        assertThat(overdue.consumedPct()).isEqualTo(125);

        assertThat(SlaStateEvaluator.evaluate(policy, -5, false, false, null).consumedSeconds()).isZero();
    }
}
