package com.itsupport.commandcenter.sla.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** TASK-025: the calendar aggregate keeps the engine's invariants. */
class BusinessCalendarTest {

    @Test
    void shouldCreateAnEmptyCalendarWithANormalizedNameAndZone() {
        BusinessCalendar calendar = BusinessCalendar.create(UUID.randomUUID(), "  Office  ", " Europe/Lisbon ", true);

        assertThat(calendar.getName()).isEqualTo("Office");
        assertThat(calendar.getZoneId()).isEqualTo("Europe/Lisbon");
        assertThat(calendar.isDefaultCalendar()).isTrue();
        assertThat(calendar.getWorkingHours()).isEmpty();
        assertThat(calendar.getHolidays()).isEmpty();
        assertThat(calendar.toSlaCalendar().hasWorkingTime()).isFalse();
    }

    @Test
    void shouldRejectInvalidNamesAndZones() {
        assertThatThrownBy(() -> BusinessCalendar.create(UUID.randomUUID(), " ", "UTC", false))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> BusinessCalendar.create(UUID.randomUUID(), "x".repeat(101), "UTC", false))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> BusinessCalendar.create(UUID.randomUUID(), "Office", "Mars/Olympus", false))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Unknown time zone");
        assertThatThrownBy(() -> BusinessCalendar.create(UUID.randomUUID(), "Office", "A/" + "b".repeat(70), false))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void shouldRenameChangeZoneAndDefaultFlag() {
        BusinessCalendar calendar = BusinessCalendar.create(UUID.randomUUID(), "Office", "Europe/Lisbon", false);

        calendar.rename("Support desk");
        calendar.changeZone("America/New_York");
        calendar.markDefault(true);

        assertThat(calendar.getName()).isEqualTo("Support desk");
        assertThat(calendar.toSlaCalendar().zone()).isEqualTo(ZoneId.of("America/New_York"));
        assertThat(calendar.isDefaultCalendar()).isTrue();
    }

    @Test
    void shouldBuildTheEngineCalendarFromItsWindowsAndHolidays() {
        BusinessCalendar calendar = BusinessCalendar.create(UUID.randomUUID(), "Office", "Europe/Lisbon", false);
        calendar.addWorkingHours(UUID.randomUUID(), WorkingInterval.of(DayOfWeek.MONDAY, "14:00", "18:00"));
        calendar.addWorkingHours(UUID.randomUUID(), WorkingInterval.of(DayOfWeek.MONDAY, "09:00", "13:00"));
        CalendarHoliday christmas = calendar.addHoliday(UUID.randomUUID(), LocalDate.parse("2026-12-25"),
                "  Christmas  ", true);

        SlaCalendar engine = calendar.toSlaCalendar();

        assertThat(engine.intervalsOn(DayOfWeek.MONDAY)).extracting(WorkingInterval::startSecond)
                .containsExactly(9 * 3600, 14 * 3600);
        assertThat(engine.isHoliday(LocalDate.parse("2031-12-25"))).isTrue();
        assertThat(christmas.getDescription()).isEqualTo("Christmas");
    }

    @Test
    void shouldRejectAnOverlappingWindowAndASecondHolidayOnTheSameDate() {
        BusinessCalendar calendar = BusinessCalendar.create(UUID.randomUUID(), "Office", "Europe/Lisbon", false);
        calendar.addWorkingHours(UUID.randomUUID(), WorkingInterval.of(DayOfWeek.MONDAY, "09:00", "13:00"));
        calendar.addHoliday(UUID.randomUUID(), LocalDate.parse("2026-12-25"), null, true);

        assertThatThrownBy(() -> calendar.addWorkingHours(UUID.randomUUID(),
                WorkingInterval.of(DayOfWeek.MONDAY, "12:00", "14:00")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("overlap");
        assertThatThrownBy(() -> calendar.addHoliday(UUID.randomUUID(), LocalDate.parse("2026-12-25"), "again", false))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> calendar.addHoliday(UUID.randomUUID(), LocalDate.parse("2026-12-26"),
                "x".repeat(201), false))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(calendar.getWorkingHours()).hasSize(1);
        assertThat(calendar.getHolidays()).hasSize(1);
    }

    @Test
    void shouldRemoveWindowsAndHolidaysById() {
        BusinessCalendar calendar = BusinessCalendar.create(UUID.randomUUID(), "Office", "Europe/Lisbon", false);
        CalendarWorkingHours monday = calendar.addWorkingHours(UUID.randomUUID(),
                WorkingInterval.of(DayOfWeek.MONDAY, "09:00", "13:00"));
        CalendarHoliday holiday = calendar.addHoliday(UUID.randomUUID(), LocalDate.parse("2026-12-25"), " ", true);

        assertThat(calendar.removeWorkingHours(monday.getId())).isTrue();
        assertThat(calendar.removeWorkingHours(UUID.randomUUID())).isFalse();
        assertThat(calendar.removeHoliday(holiday.getId())).isTrue();
        assertThat(calendar.removeHoliday(holiday.getId())).isFalse();
        assertThat(holiday.getDescription()).isNull();
        assertThat(calendar.toSlaCalendar().hasWorkingTime()).isFalse();
    }
}
