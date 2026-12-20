package com.itsupport.commandcenter.sla.application;

import com.itsupport.commandcenter.sla.domain.BusinessCalendar;
import com.itsupport.commandcenter.sla.domain.CalendarHoliday;
import com.itsupport.commandcenter.sla.domain.Holiday;
import com.itsupport.commandcenter.sla.domain.WorkingInterval;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** A business calendar as the API shows it (SLA_ARCHITECTURE.md §3). */
public record SlaCalendarView(UUID id, String name, String zoneId, boolean defaultCalendar,
        List<WorkingHoursView> workingHours, List<HolidayView> holidays, Long version) {

    /** A weekly working window; times are {@code HH:mm} (or {@code HH:mm:ss}), {@code 24:00} = end of day. */
    public record WorkingHoursView(String day, String start, String end) {
    }

    public record HolidayView(LocalDate date, String description, boolean recurringYearly) {
    }

    static SlaCalendarView of(BusinessCalendar calendar) {
        List<WorkingHoursView> hours = calendar.getWorkingHours().stream()
                .map(h -> h.toInterval())
                .map(SlaCalendarView::hours)
                .toList();
        List<HolidayView> holidays = calendar.getHolidays().stream().map(SlaCalendarView::holiday).toList();
        return new SlaCalendarView(calendar.getId(), calendar.getName(), calendar.getZoneId(),
                calendar.isDefaultCalendar(), hours, holidays, calendar.getVersion());
    }

    private static WorkingHoursView hours(WorkingInterval interval) {
        return new WorkingHoursView(interval.day().name(), time(interval.startSecond()), time(interval.endSecond()));
    }

    private static HolidayView holiday(CalendarHoliday entry) {
        Holiday holiday = entry.toHoliday();
        return new HolidayView(holiday.date(), entry.getDescription(), holiday.recurringYearly());
    }

    static String time(int secondOfDay) {
        int hours = secondOfDay / 3600;
        int minutes = secondOfDay % 3600 / 60;
        int seconds = secondOfDay % 60;
        return seconds == 0 ? String.format("%02d:%02d", hours, minutes)
                : String.format("%02d:%02d:%02d", hours, minutes, seconds);
    }
}
