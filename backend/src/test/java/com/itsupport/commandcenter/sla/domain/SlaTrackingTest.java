package com.itsupport.commandcenter.sla.domain;

import static com.itsupport.commandcenter.sla.domain.BusinessTimeCalculatorTest.lisbon;
import static com.itsupport.commandcenter.sla.domain.BusinessTimeCalculatorTest.office;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * TASK-026: the SLA clock of a cycle (SLA_ARCHITECTURE.md §4–§7, §10): deadlines, waiting with and
 * without the pause rule, pauses across non-working time, the breach boundary, resolution, reopen
 * cycles and NOT_CONFIGURED. Fixed instants only.
 */
class SlaTrackingTest {

    private static final long HOUR = 3600;
    private static final Instant T0 = Instant.parse("2026-12-21T09:00:00Z");

    private static SlaPolicy policy(SlaTimingMode mode, long target, Long response, boolean pauses) {
        UUID calendar = mode == SlaTimingMode.BUSINESS ? UUID.randomUUID() : null;
        return SlaPolicy.create(UUID.randomUUID(), new SlaPolicyTerms(UUID.randomUUID(), calendar, mode, response, target,
                pauses, 75, 90, List.of(100)), T0.minusSeconds(86_400));
    }

    private static SlaTracking start(SlaPolicy policy, Instant at, SlaDeadlineCalculator clock) {
        return SlaTracking.start(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), at, policy, clock);
    }

    private final SlaDeadlineCalculator calendarClock = SlaDeadlineCalculator.calendarTime();

    // ---------------------------------------------------------------- NOT_CONFIGURED

    @Test
    void shouldTrackACycleWithoutAPolicyAsNotConfiguredWithoutADeadline() {
        SlaTracking tracking = start(null, T0, calendarClock);

        assertThat(tracking.getState()).isEqualTo(SlaState.NOT_CONFIGURED);
        assertThat(tracking.getPolicyId()).isNull();
        assertThat(tracking.getDeadlineAt()).isNull();
        assertThat(tracking.getResponseDeadlineAt()).isNull();
        assertThat(tracking.getLastEvaluatedAt()).isEqualTo(T0);

        tracking.startWaiting(T0.plusSeconds(100));
        tracking.endWaiting(T0.plusSeconds(400), null, calendarClock);
        SlaEvaluation evaluation = tracking.evaluate(T0.plusSeconds(5000), null, calendarClock);

        assertThat(evaluation.state()).isEqualTo(SlaState.NOT_CONFIGURED);
        assertThat(tracking.getWaitingSeconds()).isEqualTo(300);
        assertThat(tracking.getConsumedSeconds()).isEqualTo(5000);
        assertThat(evaluation.remainingSeconds()).isNull();

        tracking.resolve(T0.plusSeconds(6000), null, calendarClock);
        assertThat(tracking.getState()).isEqualTo(SlaState.NOT_CONFIGURED);
        assertThat(tracking.getResolvedAt()).isEqualTo(T0.plusSeconds(6000));
        assertThat(tracking.getBreachedAt()).isNull();
    }

    // ---------------------------------------------------------------- deadlines

    @Test
    void shouldStartWithinTheSlaWithResolutionAndResponseDeadlines() {
        SlaPolicy policy = policy(SlaTimingMode.CALENDAR, 1000, 300L, true);
        SlaTracking tracking = start(policy, T0, calendarClock);

        assertThat(tracking.getPolicyId()).isEqualTo(policy.getId());
        assertThat(tracking.getState()).isEqualTo(SlaState.WITHIN_SLA);
        assertThat(tracking.getDeadlineAt()).isEqualTo(T0.plusSeconds(1000));
        assertThat(tracking.getResponseDeadlineAt()).isEqualTo(T0.plusSeconds(300));
        assertThat(tracking.getConsumedSeconds()).isZero();
        assertThat(tracking.getWaitingSeconds()).isZero();
        assertThat(tracking.isOpen()).isTrue();
        assertThat(tracking.isWaiting()).isFalse();
        assertThat(tracking.getCycleStartedAt()).isEqualTo(T0);
        assertThat(tracking.getCycleId()).isNotNull();
        assertThat(tracking.getTicketId()).isNotNull();
    }

    @Test
    void shouldPlaceABusinessDeadlineOnWorkingHoursOnly() {
        SlaPolicy policy = policy(SlaTimingMode.BUSINESS, 8 * HOUR, null, true);
        SlaDeadlineCalculator clock = SlaDeadlineCalculator.forPolicy(policy.terms(), office());
        SlaTracking tracking = start(policy, lisbon("2026-12-18T17:00"), clock);

        assertThat(tracking.getDeadlineAt()).isEqualTo(lisbon("2026-12-21T17:00"));
        assertThat(tracking.getResponseDeadlineAt()).isNull();
        // Saturday and Sunday consume nothing.
        assertThat(tracking.evaluate(lisbon("2026-12-20T23:00"), policy.terms(), clock).consumedSeconds())
                .isEqualTo(HOUR);
    }

    // ---------------------------------------------------------------- thresholds and breach boundary

    @Test
    void shouldBreachOnlyPastTheTargetAndRecordTheBreachOnce() {
        SlaPolicy policy = policy(SlaTimingMode.CALENDAR, 1000, null, true);
        SlaPolicyTerms terms = policy.terms();
        SlaTracking tracking = start(policy, T0, calendarClock);

        assertThat(tracking.evaluate(T0.plusSeconds(749), terms, calendarClock).state()).isEqualTo(SlaState.WITHIN_SLA);
        assertThat(tracking.evaluate(T0.plusSeconds(750), terms, calendarClock).state()).isEqualTo(SlaState.APPROACHING);
        assertThat(tracking.evaluate(T0.plusSeconds(900), terms, calendarClock).state()).isEqualTo(SlaState.CRITICAL);
        assertThat(tracking.evaluate(T0.plusSeconds(1000), terms, calendarClock).state()).isEqualTo(SlaState.CRITICAL);
        assertThat(tracking.getBreachedAt()).isNull();

        assertThat(tracking.evaluate(T0.plusSeconds(1001), terms, calendarClock).state()).isEqualTo(SlaState.BREACHED);
        assertThat(tracking.getBreachedAt()).isEqualTo(T0.plusSeconds(1000));
        tracking.evaluate(T0.plusSeconds(5000), terms, calendarClock);
        assertThat(tracking.getBreachedAt()).isEqualTo(T0.plusSeconds(1000));
        assertThat(tracking.getLastEvaluatedAt()).isEqualTo(T0.plusSeconds(5000));
        assertThat(tracking.getConsumedSeconds()).isEqualTo(5000);
    }

    // ---------------------------------------------------------------- waiting

    @Test
    void shouldStopTheClockFreezeTheStateAndMoveTheDeadlineWhenWaitingPauses() {
        SlaPolicy policy = policy(SlaTimingMode.CALENDAR, 1000, null, true);
        SlaPolicyTerms terms = policy.terms();
        SlaTracking tracking = start(policy, T0, calendarClock);
        tracking.evaluate(T0.plusSeconds(800), terms, calendarClock);
        assertThat(tracking.getState()).isEqualTo(SlaState.APPROACHING);

        tracking.startWaiting(T0.plusSeconds(800));
        tracking.startWaiting(T0.plusSeconds(900));
        SlaEvaluation waiting = tracking.evaluate(T0.plusSeconds(2000), terms, calendarClock);

        assertThat(tracking.getPausedSince()).isEqualTo(T0.plusSeconds(800));
        assertThat(waiting.paused()).isTrue();
        assertThat(waiting.consumedSeconds()).isEqualTo(800);
        assertThat(waiting.state()).isEqualTo(SlaState.APPROACHING);
        assertThat(tracking.getDeadlineAt()).isEqualTo(T0.plusSeconds(1000));

        tracking.endWaiting(T0.plusSeconds(1800), terms, calendarClock);
        assertThat(tracking.getWaitingSeconds()).isEqualTo(1000);
        assertThat(tracking.getPausedSince()).isNull();
        assertThat(tracking.getDeadlineAt()).isEqualTo(T0.plusSeconds(2000));
        assertThat(tracking.evaluate(T0.plusSeconds(1900), terms, calendarClock).state()).isEqualTo(SlaState.CRITICAL);
        assertThat(tracking.evaluate(T0.plusSeconds(2001), terms, calendarClock).state()).isEqualTo(SlaState.BREACHED);
        assertThat(tracking.getBreachedAt()).isEqualTo(T0.plusSeconds(2000));
    }

    @Test
    void shouldRecordWaitingWithoutStoppingTheClockWhenThePolicyDoesNotPause() {
        SlaPolicy policy = policy(SlaTimingMode.CALENDAR, 1000, null, false);
        SlaPolicyTerms terms = policy.terms();
        SlaTracking tracking = start(policy, T0, calendarClock);

        tracking.startWaiting(T0.plusSeconds(600));
        SlaEvaluation waiting = tracking.evaluate(T0.plusSeconds(800), terms, calendarClock);
        assertThat(waiting.paused()).isFalse();
        assertThat(waiting.consumedSeconds()).isEqualTo(800);
        assertThat(waiting.state()).isEqualTo(SlaState.APPROACHING);

        tracking.endWaiting(T0.plusSeconds(900), terms, calendarClock);
        assertThat(tracking.getWaitingSeconds()).isEqualTo(300);
        assertThat(tracking.getDeadlineAt()).isEqualTo(T0.plusSeconds(1000));
        assertThat(tracking.evaluate(T0.plusSeconds(1001), terms, calendarClock).state()).isEqualTo(SlaState.BREACHED);
    }

    @Test
    void shouldPauseAcrossNonWorkingTimeInBusinessMode() {
        SlaPolicy policy = policy(SlaTimingMode.BUSINESS, 8 * HOUR, null, true);
        SlaPolicyTerms terms = policy.terms();
        SlaDeadlineCalculator clock = SlaDeadlineCalculator.forPolicy(terms, office());
        SlaTracking tracking = start(policy, lisbon("2026-12-21T09:00"), clock);
        assertThat(tracking.getDeadlineAt()).isEqualTo(lisbon("2026-12-21T18:00"));

        // Waiting from Monday 17:00 to Tuesday 10:00: 1 h on Monday + 1 h on Tuesday of business time.
        tracking.startWaiting(lisbon("2026-12-21T17:00"));
        tracking.endWaiting(lisbon("2026-12-22T10:00"), terms, clock);

        assertThat(tracking.getWaitingSeconds()).isEqualTo(2 * HOUR);
        assertThat(tracking.getDeadlineAt()).isEqualTo(lisbon("2026-12-22T11:00"));
        assertThat(tracking.evaluate(lisbon("2026-12-22T10:30"), terms, clock).consumedSeconds())
                .isEqualTo(7 * HOUR + HOUR / 2);
        assertThat(tracking.evaluate(lisbon("2026-12-22T11:00"), terms, clock).state()).isEqualTo(SlaState.CRITICAL);
        assertThat(tracking.evaluate(lisbon("2026-12-22T11:00:01"), terms, clock).state()).isEqualTo(SlaState.BREACHED);
    }

    @Test
    void shouldIgnoreLeavingWaitingWhenNotWaiting() {
        SlaPolicy policy = policy(SlaTimingMode.CALENDAR, 1000, null, true);
        SlaTracking tracking = start(policy, T0, calendarClock);

        tracking.endWaiting(T0.plusSeconds(10), policy.terms(), calendarClock);

        assertThat(tracking.getWaitingSeconds()).isZero();
        assertThat(tracking.getDeadlineAt()).isEqualTo(T0.plusSeconds(1000));
    }

    // ---------------------------------------------------------------- resolution and reopen

    @Test
    void shouldResolveWithinTheSlaAtExactlyTheTarget() {
        SlaPolicy policy = policy(SlaTimingMode.CALENDAR, 1000, null, true);
        SlaTracking tracking = start(policy, T0, calendarClock);

        SlaEvaluation resolved = tracking.resolve(T0.plusSeconds(1000), policy.terms(), calendarClock);

        assertThat(resolved.state()).isEqualTo(SlaState.RESOLVED_WITHIN_SLA);
        assertThat(tracking.getBreachedAt()).isNull();
        assertThat(tracking.isOpen()).isFalse();
        // A later evaluation keeps the final values: consumed is counted up to the resolution.
        assertThat(tracking.evaluate(T0.plusSeconds(9000), policy.terms(), calendarClock).consumedSeconds())
                .isEqualTo(1000);
        assertThat(tracking.getState()).isEqualTo(SlaState.RESOLVED_WITHIN_SLA);
    }

    @Test
    void shouldResolveOutsideTheSlaAndRecordWhenItWasBreached() {
        SlaPolicy policy = policy(SlaTimingMode.CALENDAR, 1000, null, true);
        SlaTracking tracking = start(policy, T0, calendarClock);

        assertThat(tracking.resolve(T0.plusSeconds(1500), policy.terms(), calendarClock).state())
                .isEqualTo(SlaState.RESOLVED_OUTSIDE_SLA);
        assertThat(tracking.getBreachedAt()).isEqualTo(T0.plusSeconds(1000));
        assertThatThrownBy(() -> tracking.startWaiting(T0.plusSeconds(1600))).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> tracking.resolve(T0.plusSeconds(1600), policy.terms(), calendarClock))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void shouldCloseTheWaitingIntervalWhenResolvedWhileWaiting() {
        SlaPolicy policy = policy(SlaTimingMode.CALENDAR, 1000, null, true);
        SlaTracking tracking = start(policy, T0, calendarClock);
        tracking.startWaiting(T0.plusSeconds(500));

        SlaEvaluation resolved = tracking.resolve(T0.plusSeconds(1700), policy.terms(), calendarClock);

        assertThat(tracking.getWaitingSeconds()).isEqualTo(1200);
        assertThat(tracking.getPausedSince()).isNull();
        assertThat(resolved.consumedSeconds()).isEqualTo(500);
        assertThat(resolved.state()).isEqualTo(SlaState.RESOLVED_WITHIN_SLA);
        assertThat(resolved.paused()).isFalse();
    }

    @Test
    void shouldGiveAReopenedCycleTheFullTargetAgain() {
        SlaPolicy policy = policy(SlaTimingMode.CALENDAR, 1000, null, true);
        SlaTracking first = start(policy, T0, calendarClock);
        first.resolve(T0.plusSeconds(1500), policy.terms(), calendarClock);

        Instant reopenedAt = T0.plusSeconds(10_000);
        SlaTracking second = SlaTracking.start(UUID.randomUUID(), UUID.randomUUID(), first.getTicketId(), reopenedAt,
                policy, calendarClock);

        assertThat(second.getDeadlineAt()).isEqualTo(reopenedAt.plusSeconds(1000));
        assertThat(second.getState()).isEqualTo(SlaState.WITHIN_SLA);
        assertThat(first.getState()).isEqualTo(SlaState.RESOLVED_OUTSIDE_SLA);
    }

    @Test
    void shouldGiveALiveSnapshotWithoutChangingTheStoredValues() {
        SlaPolicy policy = policy(SlaTimingMode.CALENDAR, 1000, null, true);
        SlaTracking tracking = start(policy, T0, calendarClock);

        SlaEvaluation live = tracking.snapshot(T0.plusSeconds(1200), policy.terms(), calendarClock);

        assertThat(live.state()).isEqualTo(SlaState.BREACHED);
        assertThat(live.consumedSeconds()).isEqualTo(1200);
        assertThat(tracking.getState()).isEqualTo(SlaState.WITHIN_SLA);
        assertThat(tracking.getConsumedSeconds()).isZero();
        assertThat(tracking.getBreachedAt()).isNull();
        assertThat(tracking.getLastEvaluatedAt()).isEqualTo(T0);
        assertThatThrownBy(() -> tracking.snapshot(T0, null, calendarClock)).isInstanceOf(IllegalArgumentException.class);
    }

    // ---------------------------------------------------------------- milestones and guards

    @Test
    void shouldRecordFirstResponseAndInvestigationStartOnlyOnce() {
        SlaTracking tracking = start(null, T0, calendarClock);

        tracking.recordFirstResponse(T0.plusSeconds(10));
        tracking.recordFirstResponse(T0.plusSeconds(20));
        tracking.recordInvestigationStarted(T0.plusSeconds(30));
        tracking.recordInvestigationStarted(T0.plusSeconds(40));

        assertThat(tracking.getFirstResponseAt()).isEqualTo(T0.plusSeconds(10));
        assertThat(tracking.getInvestigationStartedAt()).isEqualTo(T0.plusSeconds(30));
    }

    @Test
    void shouldRejectTermsThatAreNotThoseOfTheCycle() {
        SlaPolicy policy = policy(SlaTimingMode.CALENDAR, 1000, null, true);
        SlaTracking configured = start(policy, T0, calendarClock);
        SlaTracking notConfigured = start(null, T0, calendarClock);

        assertThatThrownBy(() -> configured.evaluate(T0, null, calendarClock)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> notConfigured.evaluate(T0, policy.terms(), calendarClock))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> SlaTracking.start(UUID.randomUUID(), null, UUID.randomUUID(), T0, null, calendarClock))
                .isInstanceOf(NullPointerException.class);
    }
}
