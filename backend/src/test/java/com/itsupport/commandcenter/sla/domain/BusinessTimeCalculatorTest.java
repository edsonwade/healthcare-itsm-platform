package com.itsupport.commandcenter.sla.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * TASK-025: the two SLA time primitives (SLA_ARCHITECTURE.md §5, §10). Every instant is fixed; no
 * test reads the system clock.
 *
 * <p>Office calendar used by most tests: Europe/Lisbon, Monday to Friday 09:00-13:00 and
 * 14:00-18:00 (8 working hours a day), one-off holiday 2026-12-08 and yearly holiday 25 December.
 * In December Lisbon is on UTC+0.
 */
class BusinessTimeCalculatorTest {

    private static final ZoneId LISBON = ZoneId.of("Europe/Lisbon");
    private static final long HOUR = 3600;
    private static final Set<DayOfWeek> WEEKDAYS = EnumSet.range(DayOfWeek.MONDAY, DayOfWeek.FRIDAY);

    private final BusinessTimeCalculator calculator = new BusinessTimeCalculator();

    static SlaCalendar office() {
        List<WorkingInterval> intervals = new ArrayList<>();
        for (DayOfWeek day : WEEKDAYS) {
            intervals.add(WorkingInterval.of(day, "09:00", "13:00"));
            intervals.add(WorkingInterval.of(day, "14:00", "18:00"));
        }
        return SlaCalendar.of(LISBON, intervals, List.of(
                new Holiday(LocalDate.parse("2026-12-08"), false),
                new Holiday(LocalDate.parse("2026-12-25"), true)));
    }

    /** Every day, the whole day, in the given zone (to observe DST on weekends too). */
    static SlaCalendar allDay(ZoneId zone) {
        List<WorkingInterval> intervals = new ArrayList<>();
        for (DayOfWeek day : DayOfWeek.values()) {
            intervals.add(new WorkingInterval(day, 0, WorkingInterval.SECONDS_PER_DAY));
        }
        return SlaCalendar.of(zone, intervals, List.of());
    }

    static Instant lisbon(String localDateTime) {
        return LocalDateTime.parse(localDateTime).atZone(LISBON).toInstant();
    }

    @Nested
    class AddBusinessSeconds {

        private final SlaCalendar office = office();

        @Test
        void shouldStayInsideOneWorkingInterval() {
            assertThat(calculator.addBusinessSeconds(lisbon("2026-12-21T09:30"), HOUR, office))
                    .isEqualTo(lisbon("2026-12-21T10:30"));
        }

        @Test
        void shouldSkipTheLunchBreakBetweenTwoIntervalsOfTheSameDay() {
            assertThat(calculator.addBusinessSeconds(lisbon("2026-12-21T12:30"), HOUR, office))
                    .isEqualTo(lisbon("2026-12-21T14:30"));
        }

        @Test
        void shouldContinueOnTheNextWorkingDayOvernight() {
            assertThat(calculator.addBusinessSeconds(lisbon("2026-12-21T17:30"), HOUR, office))
                    .isEqualTo(lisbon("2026-12-22T09:30"));
        }

        @Test
        void shouldStartCountingAtOpeningWhenStartedBeforeIt() {
            assertThat(calculator.addBusinessSeconds(lisbon("2026-12-21T07:00"), 60, office))
                    .isEqualTo(lisbon("2026-12-21T09:01"));
        }

        @Test
        void shouldSkipTheWeekend() {
            assertThat(calculator.addBusinessSeconds(lisbon("2026-12-18T17:00"), 2 * HOUR, office))
                    .isEqualTo(lisbon("2026-12-21T10:00"));
        }

        @Test
        void shouldSkipAYearlyHolidayAndTheWeekendAfterIt() {
            // Thu 24 Dec 17:00 -> 1 h on Thursday, Fri 25 Dec holiday, weekend, Mon 28 Dec 09:00 + 1 h.
            assertThat(calculator.addBusinessSeconds(lisbon("2026-12-24T17:00"), 2 * HOUR, office))
                    .isEqualTo(lisbon("2026-12-28T10:00"));
        }

        @Test
        void shouldSkipAOneOffHoliday() {
            // Mon 7 Dec 17:00 -> 1 h, Tue 8 Dec holiday, Wed 9 Dec 09:00 + 1 h.
            assertThat(calculator.addBusinessSeconds(lisbon("2026-12-07T17:00"), 2 * HOUR, office))
                    .isEqualTo(lisbon("2026-12-09T10:00"));
        }

        @Test
        void shouldEndExactlyAtTheEndOfAnInterval() {
            assertThat(calculator.addBusinessSeconds(lisbon("2026-12-21T09:00"), 4 * HOUR, office))
                    .isEqualTo(lisbon("2026-12-21T13:00"));
        }

        @Test
        void shouldReturnTheStartForZeroSecondsEvenOutsideWorkingTime() {
            Instant sunday = lisbon("2026-12-20T03:00");

            assertThat(calculator.addBusinessSeconds(sunday, 0, office)).isEqualTo(sunday);
        }

        @Test
        void shouldSpanSeveralWeeks() {
            // 10 working days of 8 h from Monday 09:00 (one-off and yearly holidays are not in these weeks).
            assertThat(calculator.addBusinessSeconds(lisbon("2026-11-09T09:00"), 80 * HOUR, office))
                    .isEqualTo(lisbon("2026-11-20T18:00"));
        }

        @Test
        void shouldKeepSubSecondPrecisionOfTheStart() {
            Instant start = lisbon("2026-12-21T09:00").plusMillis(250);

            assertThat(calculator.addBusinessSeconds(start, 10, office))
                    .isEqualTo(lisbon("2026-12-21T09:00:10").plusMillis(250));
        }

        @Test
        void shouldRejectNegativeSeconds() {
            assertThatThrownBy(() -> calculator.addBusinessSeconds(lisbon("2026-12-21T09:00"), -1, office))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        void shouldRefuseACalendarWithoutWorkingHours() {
            SlaCalendar empty = SlaCalendar.of(LISBON, List.of(), List.of());

            assertThatThrownBy(() -> calculator.addBusinessSeconds(lisbon("2026-12-21T09:00"), 1, empty))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("no working hours");
        }

        @Test
        void shouldGiveUpWhenHolidaysCoverEveryWorkingDay() {
            List<Holiday> everyDay = new ArrayList<>();
            for (LocalDate day = LocalDate.parse("2028-01-01"); day.getYear() == 2028; day = day.plusDays(1)) {
                everyDay.add(new Holiday(day, true)); // 2028 is a leap year: all 366 month-days
            }
            SlaCalendar closed = SlaCalendar.of(LISBON,
                    List.of(WorkingInterval.of(DayOfWeek.MONDAY, "09:00", "18:00")), everyDay);

            assertThatThrownBy(() -> calculator.addBusinessSeconds(lisbon("2026-12-21T09:00"), 1, closed))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("no working time");
        }
    }

    @Nested
    class BusinessSecondsBetween {

        private final SlaCalendar office = office();

        @Test
        void shouldCountAWholeWorkingDayWithoutTheLunchBreak() {
            assertThat(calculator.businessSecondsBetween(lisbon("2026-12-21T00:00"), lisbon("2026-12-22T00:00"), office))
                    .isEqualTo(8 * HOUR);
        }

        @Test
        void shouldCountOnlyTheWorkingPartOfAPartialDay() {
            assertThat(calculator.businessSecondsBetween(lisbon("2026-12-21T11:15"), lisbon("2026-12-21T15:45"), office))
                    .isEqualTo(Duration.ofMinutes(105 + 105).toSeconds());
        }

        @Test
        void shouldCountAWeekWithoutWeekendAndHoliday() {
            // Mon 21 Dec to Mon 28 Dec: Mon-Thu working, Fri 25 yearly holiday, weekend.
            assertThat(calculator.businessSecondsBetween(lisbon("2026-12-21T00:00"), lisbon("2026-12-28T00:00"), office))
                    .isEqualTo(4 * 8 * HOUR);
        }

        @Test
        void shouldApplyAYearlyHolidayInLaterYearsButAOneOffHolidayOnlyOnce() {
            // Mon 25 Dec 2028 (yearly holiday) and Wed 8 Dec 2027 (the one-off date was 2026 only).
            assertThat(calculator.businessSecondsBetween(lisbon("2028-12-25T00:00"), lisbon("2028-12-26T00:00"), office))
                    .isZero();
            assertThat(calculator.businessSecondsBetween(lisbon("2027-12-08T00:00"), lisbon("2027-12-09T00:00"), office))
                    .isEqualTo(8 * HOUR);
        }

        @Test
        void shouldBeZeroOverAWeekend() {
            assertThat(calculator.businessSecondsBetween(lisbon("2026-12-18T18:00"), lisbon("2026-12-21T09:00"), office))
                    .isZero();
        }

        @Test
        void shouldBeZeroForTheSameInstant() {
            Instant now = lisbon("2026-12-21T10:00");

            assertThat(calculator.businessSecondsBetween(now, now, office)).isZero();
        }

        @Test
        void shouldBeNegativeWhenTheEndIsBeforeTheStart() {
            assertThat(calculator.businessSecondsBetween(lisbon("2026-12-21T11:00"), lisbon("2026-12-21T10:00"), office))
                    .isEqualTo(-HOUR);
        }

        @Test
        void shouldBeZeroForACalendarWithoutWorkingHours() {
            SlaCalendar empty = SlaCalendar.of(LISBON, List.of(), List.of());

            assertThat(calculator.businessSecondsBetween(lisbon("2026-12-21T00:00"), lisbon("2026-12-28T00:00"), empty))
                    .isZero();
        }

        @Test
        void shouldUseTheCalendarZone() {
            SlaCalendar newYork = SlaCalendar.of(ZoneId.of("America/New_York"),
                    List.of(WorkingInterval.of(DayOfWeek.MONDAY, "09:00", "17:00")), List.of());

            // 14:00Z = 09:00 in New York (UTC-5 in December).
            assertThat(calculator.addBusinessSeconds(Instant.parse("2026-12-21T12:00:00Z"), HOUR, newYork))
                    .isEqualTo(Instant.parse("2026-12-21T15:00:00Z"));
        }
    }

    /** Europe/Lisbon 2026: 29 March 01:00 -> 02:00 (spring forward), 25 October 02:00 -> 01:00 (fall back). */
    @Nested
    class DaylightSavingTime {

        @Test
        void shouldCountTwentyThreeHoursOnTheSpringForwardDay() {
            assertThat(calculator.businessSecondsBetween(lisbon("2026-03-29T00:00"), lisbon("2026-03-30T00:00"),
                    allDay(LISBON))).isEqualTo(23 * HOUR);
        }

        @Test
        void shouldCountTwentyFiveHoursOnTheFallBackDay() {
            assertThat(calculator.businessSecondsBetween(lisbon("2026-10-25T00:00"), lisbon("2026-10-26T00:00"),
                    allDay(LISBON))).isEqualTo(25 * HOUR);
        }

        @Test
        void shouldAddRealElapsedSecondsAcrossTheSpringForwardGap() {
            // 00:00 WET + 2 real hours = 02:00Z = 03:00 WEST.
            assertThat(calculator.addBusinessSeconds(lisbon("2026-03-29T00:00"), 2 * HOUR, allDay(LISBON)))
                    .isEqualTo(Instant.parse("2026-03-29T02:00:00Z"))
                    .isEqualTo(lisbon("2026-03-29T03:00"));
        }

        @Test
        void shouldKeepADaytimeWindowAtNineHoursOnBothTransitionDays() {
            SlaCalendar sundays = SlaCalendar.of(LISBON,
                    List.of(WorkingInterval.of(DayOfWeek.SUNDAY, "09:00", "18:00")), List.of());

            assertThat(calculator.businessSecondsBetween(lisbon("2026-03-29T00:00"), lisbon("2026-03-30T00:00"), sundays))
                    .isEqualTo(9 * HOUR);
            assertThat(calculator.businessSecondsBetween(lisbon("2026-10-25T00:00"), lisbon("2026-10-26T00:00"), sundays))
                    .isEqualTo(9 * HOUR);
        }

        @Test
        void shouldShortenAWindowThatCrossesTheSkippedHourAndLengthenOneThatCrossesTheRepeatedHour() {
            SlaCalendar night = SlaCalendar.of(LISBON,
                    List.of(WorkingInterval.of(DayOfWeek.SUNDAY, "00:30", "03:00")), List.of());

            // Spring: 00:30 WET (00:30Z) to 03:00 WEST (02:00Z) = 1.5 h.
            assertThat(calculator.businessSecondsBetween(lisbon("2026-03-29T00:00"), lisbon("2026-03-30T00:00"), night))
                    .isEqualTo(90 * 60);
            // Fall: 00:30 WEST (23:30Z the day before) to 03:00 WET (03:00Z) = 3.5 h.
            assertThat(calculator.businessSecondsBetween(lisbon("2026-10-25T00:00"), lisbon("2026-10-26T00:00"), night))
                    .isEqualTo(210 * 60);
            // An ordinary Sunday: 2.5 h.
            assertThat(calculator.businessSecondsBetween(lisbon("2026-11-01T00:00"), lisbon("2026-11-02T00:00"), night))
                    .isEqualTo(150 * 60);
        }

        @Test
        void shouldCountNothingForAWindowThatLiesEntirelyInTheSkippedHour() {
            SlaCalendar skipped = SlaCalendar.of(LISBON,
                    List.of(WorkingInterval.of(DayOfWeek.SUNDAY, "01:15", "01:45")), List.of());

            assertThat(calculator.businessSecondsBetween(lisbon("2026-03-29T00:00"), lisbon("2026-03-30T00:00"), skipped))
                    .isZero();
            assertThat(calculator.businessSecondsBetween(lisbon("2026-04-05T00:00"), lisbon("2026-04-06T00:00"), skipped))
                    .isEqualTo(30 * 60);
        }

        @Test
        void shouldCountBothPassesOfTheRepeatedHourOnceEach() {
            SlaCalendar repeated = SlaCalendar.of(LISBON,
                    List.of(WorkingInterval.of(DayOfWeek.SUNDAY, "01:00", "02:00")), List.of());

            // 01:00 WEST (00:00Z) to 02:00 WET (02:00Z): the wall clock reads 01:xx for two real hours.
            assertThat(calculator.businessSecondsBetween(lisbon("2026-10-25T00:00"), lisbon("2026-10-26T00:00"), repeated))
                    .isEqualTo(2 * HOUR);
            assertThat(calculator.addBusinessSeconds(Instant.parse("2026-10-24T23:00:00Z"), 90 * 60, repeated))
                    .isEqualTo(Instant.parse("2026-10-25T01:30:00Z"));
        }

        @Test
        void shouldNotCountTheRepeatedHourTwiceWhenAdjacentWindowsMeetInsideIt() {
            // 00:00-01:30 ends at 01:30 WET (01:30Z); 01:30-03:00 starts at 01:30 WEST (00:30Z): they overlap.
            SlaCalendar split = SlaCalendar.of(LISBON, List.of(
                    WorkingInterval.of(DayOfWeek.SUNDAY, "00:00", "01:30"),
                    WorkingInterval.of(DayOfWeek.SUNDAY, "01:30", "03:00")), List.of());
            SlaCalendar whole = SlaCalendar.of(LISBON,
                    List.of(WorkingInterval.of(DayOfWeek.SUNDAY, "00:00", "03:00")), List.of());
            Instant dayStart = lisbon("2026-10-25T00:00");
            Instant dayEnd = lisbon("2026-10-26T00:00");

            assertThat(calculator.businessSecondsBetween(dayStart, dayEnd, split))
                    .isEqualTo(calculator.businessSecondsBetween(dayStart, dayEnd, whole))
                    .isEqualTo(4 * HOUR);
            assertThat(calculator.addBusinessSeconds(dayStart, 4 * HOUR, split))
                    .isEqualTo(Instant.parse("2026-10-25T03:00:00Z"));
        }

        @Test
        void shouldTreatAFixedOffsetZoneWithoutTransitions() {
            assertThat(calculator.businessSecondsBetween(Instant.parse("2026-03-29T00:00:00Z"),
                    Instant.parse("2026-03-30T00:00:00Z"), allDay(ZoneOffset.UTC))).isEqualTo(24 * HOUR);
        }
    }
}
