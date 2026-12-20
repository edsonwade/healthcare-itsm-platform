package com.itsupport.commandcenter.sla.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.Test;

/** TASK-025: calendar value objects and their invariants (SLA_ARCHITECTURE.md §3). */
class SlaCalendarTest {

    private static final ZoneId LISBON = ZoneId.of("Europe/Lisbon");

    @Test
    void shouldParseWallClockTimesIncludingMidnightAsEndOfDay() {
        WorkingInterval interval = WorkingInterval.of(DayOfWeek.FRIDAY, "22:30", "24:00");

        assertThat(interval.startSecond()).isEqualTo(22 * 3600 + 30 * 60);
        assertThat(interval.endSecond()).isEqualTo(WorkingInterval.SECONDS_PER_DAY);
        assertThat(interval.lengthSeconds()).isEqualTo(90 * 60);
    }

    @Test
    void shouldRejectAnEmptyReversedOrOutOfDayInterval() {
        assertThatThrownBy(() -> new WorkingInterval(DayOfWeek.MONDAY, 3600, 3600))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new WorkingInterval(DayOfWeek.MONDAY, 7200, 3600))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new WorkingInterval(DayOfWeek.MONDAY, -1, 3600))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new WorkingInterval(DayOfWeek.MONDAY, 0, WorkingInterval.SECONDS_PER_DAY + 1))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new WorkingInterval(null, 0, 3600))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> WorkingInterval.of(DayOfWeek.MONDAY, "9h", "18:00"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> WorkingInterval.of(DayOfWeek.MONDAY, "09:00", "24:30"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void shouldDetectOverlapOnlyOnTheSameDay() {
        WorkingInterval morning = WorkingInterval.of(DayOfWeek.MONDAY, "09:00", "13:00");

        assertThat(morning.overlaps(WorkingInterval.of(DayOfWeek.MONDAY, "12:00", "14:00"))).isTrue();
        assertThat(morning.overlaps(WorkingInterval.of(DayOfWeek.MONDAY, "13:00", "18:00"))).isFalse();
        assertThat(morning.overlaps(WorkingInterval.of(DayOfWeek.TUESDAY, "09:00", "13:00"))).isFalse();
    }

    @Test
    void shouldAcceptSeveralIntervalsPerDayAndSortThem() {
        SlaCalendar calendar = SlaCalendar.of(LISBON, List.of(
                WorkingInterval.of(DayOfWeek.MONDAY, "14:00", "18:00"),
                WorkingInterval.of(DayOfWeek.TUESDAY, "09:00", "12:00"),
                WorkingInterval.of(DayOfWeek.MONDAY, "09:00", "13:00"),
                WorkingInterval.of(DayOfWeek.MONDAY, "13:00", "14:00")), List.of());

        assertThat(calendar.intervalsOn(DayOfWeek.MONDAY)).extracting(WorkingInterval::startSecond)
                .containsExactly(9 * 3600, 13 * 3600, 14 * 3600);
        assertThat(calendar.intervalsOn(DayOfWeek.SUNDAY)).isEmpty();
        assertThat(calendar.intervals()).hasSize(4);
        assertThat(calendar.hasWorkingTime()).isTrue();
        assertThat(calendar.zone()).isEqualTo(LISBON);
    }

    @Test
    void shouldRejectOverlappingIntervals() {
        assertThatThrownBy(() -> SlaCalendar.of(LISBON, List.of(
                WorkingInterval.of(DayOfWeek.MONDAY, "09:00", "13:00"),
                WorkingInterval.of(DayOfWeek.MONDAY, "12:30", "18:00")), List.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("overlap");
    }

    @Test
    void shouldRejectTwoHolidaysOnTheSameDate() {
        LocalDate christmas = LocalDate.parse("2026-12-25");

        assertThatThrownBy(() -> SlaCalendar.of(LISBON, List.of(),
                List.of(new Holiday(christmas, true), new Holiday(christmas, false))))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void shouldMatchOneOffHolidaysOnTheirDateOnlyAndYearlyHolidaysEveryYear() {
        SlaCalendar calendar = SlaCalendar.of(LISBON, List.of(), List.of(
                new Holiday(LocalDate.parse("2026-12-08"), false),
                new Holiday(LocalDate.parse("2026-12-25"), true)));

        assertThat(calendar.isHoliday(LocalDate.parse("2026-12-08"))).isTrue();
        assertThat(calendar.isHoliday(LocalDate.parse("2027-12-08"))).isFalse();
        assertThat(calendar.isHoliday(LocalDate.parse("2030-12-25"))).isTrue();
        assertThat(calendar.isHoliday(LocalDate.parse("2020-12-25"))).isTrue();
        assertThat(calendar.isHoliday(LocalDate.parse("2026-12-24"))).isFalse();
        assertThat(calendar.holidays()).hasSize(2);
        assertThat(calendar.hasWorkingTime()).isFalse();
    }

    @Test
    void shouldMatchAYearlyLeapDayOnlyInLeapYears() {
        Holiday leapDay = new Holiday(LocalDate.parse("2028-02-29"), true);

        assertThat(leapDay.fallsOn(LocalDate.parse("2032-02-29"))).isTrue();
        assertThat(leapDay.fallsOn(LocalDate.parse("2027-02-28"))).isFalse();
        assertThat(leapDay.fallsOn(LocalDate.parse("2027-03-01"))).isFalse();
    }

    @Test
    void shouldRequireAZoneAndCopyItsLists() {
        assertThatThrownBy(() -> SlaCalendar.of(null, List.of(), List.of()))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new Holiday(null, false)).isInstanceOf(NullPointerException.class);
        SlaCalendar calendar = SlaCalendar.of(LISBON, List.of(), List.of());
        assertThatThrownBy(() -> calendar.intervals().add(WorkingInterval.of(DayOfWeek.MONDAY, "09:00", "10:00")))
                .isInstanceOf(UnsupportedOperationException.class);
    }
}
