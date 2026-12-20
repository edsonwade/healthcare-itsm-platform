package com.itsupport.commandcenter.sla.domain;

import static com.itsupport.commandcenter.sla.domain.BusinessTimeCalculatorTest.lisbon;
import static com.itsupport.commandcenter.sla.domain.BusinessTimeCalculatorTest.office;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** TASK-026: deadline computation in CALENDAR and BUSINESS modes (SLA_ARCHITECTURE.md §5). */
class SlaDeadlineCalculatorTest {

    private static final long HOUR = 3600;

    private static SlaPolicyTerms terms(SlaTimingMode mode, long target) {
        return new SlaPolicyTerms(UUID.randomUUID(), mode == SlaTimingMode.BUSINESS ? UUID.randomUUID() : null, mode,
                null, target, false, 50, 90, List.of());
    }

    @Test
    void shouldCountEverySecondInCalendarMode() {
        SlaDeadlineCalculator clock = SlaDeadlineCalculator.forPolicy(terms(SlaTimingMode.CALENDAR, 8 * HOUR), office());
        Instant fridayEvening = lisbon("2026-12-18T17:00");

        assertThat(clock.mode()).isEqualTo(SlaTimingMode.CALENDAR);
        assertThat(clock.addSeconds(fridayEvening, 8 * HOUR)).isEqualTo(lisbon("2026-12-19T01:00"));
        assertThat(clock.elapsedSeconds(fridayEvening, lisbon("2026-12-21T09:00"))).isEqualTo(64 * HOUR);
        assertThat(clock.elapsedSeconds(lisbon("2026-12-21T09:00"), fridayEvening)).isEqualTo(-64 * HOUR);
    }

    @Test
    void shouldSkipNightsWeekendsHolidaysAndLunchInBusinessMode() {
        SlaDeadlineCalculator clock = SlaDeadlineCalculator.forPolicy(terms(SlaTimingMode.BUSINESS, 8 * HOUR), office());
        Instant fridayEvening = lisbon("2026-12-18T17:00");

        assertThat(clock.mode()).isEqualTo(SlaTimingMode.BUSINESS);
        // Fri 17-18 (1 h), Mon 21: 09-13 (4 h) + 14-17 (3 h).
        assertThat(clock.addSeconds(fridayEvening, 8 * HOUR)).isEqualTo(lisbon("2026-12-21T17:00"));
        assertThat(clock.elapsedSeconds(fridayEvening, lisbon("2026-12-21T17:00"))).isEqualTo(8 * HOUR);
        // Mon 07-12-2026 16:00 + 4 h: Tue 08-12 is a holiday, so Wednesday.
        assertThat(clock.addSeconds(lisbon("2026-12-07T16:00"), 4 * HOUR)).isEqualTo(lisbon("2026-12-09T11:00"));
    }

    @Test
    void shouldCountPlainTimeWithoutAPolicy() {
        SlaDeadlineCalculator clock = SlaDeadlineCalculator.calendarTime();

        assertThat(clock.mode()).isEqualTo(SlaTimingMode.CALENDAR);
        assertThat(clock.addSeconds(Instant.EPOCH, 0)).isEqualTo(Instant.EPOCH);
        assertThat(clock.elapsedSeconds(Instant.EPOCH, Instant.EPOCH.plusMillis(1999))).isEqualTo(1);
    }

    @Test
    void shouldGiveTheNextWorkingTransitionOfABusinessClock() {
        SlaDeadlineCalculator clock = SlaDeadlineCalculator.forPolicy(terms(SlaTimingMode.BUSINESS, HOUR), office());

        // Inside a window: its end.
        assertThat(clock.nextWorkingTransition(lisbon("2026-12-21T10:00"))).isEqualTo(lisbon("2026-12-21T13:00"));
        assertThat(clock.nextWorkingTransition(lisbon("2026-12-21T12:59:59.500"))).isEqualTo(lisbon("2026-12-21T13:00"));
        assertThat(clock.nextWorkingTransition(lisbon("2026-12-21T14:00"))).isEqualTo(lisbon("2026-12-21T18:00"));
        // Outside: the next window start (lunch, evening, weekend, holiday).
        assertThat(clock.nextWorkingTransition(lisbon("2026-12-21T13:30"))).isEqualTo(lisbon("2026-12-21T14:00"));
        assertThat(clock.nextWorkingTransition(lisbon("2026-12-18T18:00"))).isEqualTo(lisbon("2026-12-21T09:00"));
        assertThat(clock.nextWorkingTransition(lisbon("2026-12-07T19:00"))).isEqualTo(lisbon("2026-12-09T09:00"));
        assertThat(clock.nextWorkingTransition(lisbon("2026-12-08T10:00"))).isEqualTo(lisbon("2026-12-09T09:00"));
    }

    @Test
    void shouldSayWhetherTheClockCountsNow() {
        SlaDeadlineCalculator clock = SlaDeadlineCalculator.forPolicy(terms(SlaTimingMode.BUSINESS, HOUR), office());

        // Inside a window (its first and last second included): counting.
        assertThat(clock.isCounting(lisbon("2026-12-21T09:00"))).isTrue();
        assertThat(clock.isCounting(lisbon("2026-12-21T12:59:59"))).isTrue();
        // Window end, lunch, evening, weekend, holiday: not counting.
        assertThat(clock.isCounting(lisbon("2026-12-21T13:00"))).isFalse();
        assertThat(clock.isCounting(lisbon("2026-12-21T13:30"))).isFalse();
        assertThat(clock.isCounting(lisbon("2026-12-21T19:00"))).isFalse();
        assertThat(clock.isCounting(lisbon("2026-12-19T10:00"))).isFalse();
        assertThat(clock.isCounting(lisbon("2026-12-08T10:00"))).isFalse();
        // CALENDAR always counts.
        assertThat(SlaDeadlineCalculator.calendarTime().isCounting(lisbon("2026-12-19T03:00"))).isTrue();
        assertThatThrownBy(() -> clock.isCounting(null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void shouldEndAWholeDayWindowAtMidnightAndGiveNoTransitionWithoutWorkingTime() {
        SlaPolicyTerms business = terms(SlaTimingMode.BUSINESS, HOUR);
        SlaDeadlineCalculator allDay = SlaDeadlineCalculator.forPolicy(business,
                BusinessTimeCalculatorTest.allDay(java.time.ZoneOffset.UTC));
        assertThat(allDay.nextWorkingTransition(Instant.parse("2026-12-21T10:00:00Z")))
                .isEqualTo(Instant.parse("2026-12-22T00:00:00Z"));

        SlaDeadlineCalculator noWork = SlaDeadlineCalculator.forPolicy(business,
                SlaCalendar.of(java.time.ZoneOffset.UTC, List.of(), List.of()));
        assertThat(noWork.nextWorkingTransition(Instant.EPOCH)).isNull();
        assertThat(SlaDeadlineCalculator.calendarTime().nextWorkingTransition(Instant.EPOCH)).isNull();
        assertThatThrownBy(() -> SlaDeadlineCalculator.calendarTime().nextWorkingTransition(null))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void shouldRejectMissingCalendarAndNegativeSeconds() {
        assertThatThrownBy(() -> SlaDeadlineCalculator.forPolicy(terms(SlaTimingMode.BUSINESS, HOUR), null))
                .isInstanceOf(NullPointerException.class).hasMessageContaining("business calendar");
        assertThatThrownBy(() -> SlaDeadlineCalculator.forPolicy(null, office())).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> SlaDeadlineCalculator.calendarTime().addSeconds(Instant.EPOCH, -1))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> SlaDeadlineCalculator.calendarTime().addSeconds(null, 1))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> SlaDeadlineCalculator.calendarTime().elapsedSeconds(null, Instant.EPOCH))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> SlaDeadlineCalculator.calendarTime().elapsedSeconds(Instant.EPOCH, null))
                .isInstanceOf(NullPointerException.class);
    }
}
