package com.itsupport.commandcenter.sla.application.command;

import java.time.LocalDate;
import java.util.List;

/**
 * The whole content of a business calendar as the owner saves it: name, zone, default flag, weekly
 * working windows and holidays. Saving replaces the windows and holidays with these.
 *
 * @param expectedVersion the version the owner edited (optimistic locking on update); ignored on create
 */
public record SaveSlaCalendarCommand(String name, String zoneId, boolean defaultCalendar,
        List<WorkingHours> workingHours, List<HolidayEntry> holidays, Long expectedVersion) {

    /**
     * @param day   {@code MONDAY} to {@code SUNDAY}
     * @param start {@code HH:mm}
     * @param end   {@code HH:mm}, {@code 24:00} for end of day
     */
    public record WorkingHours(String day, String start, String end) {
    }

    public record HolidayEntry(LocalDate date, String description, boolean recurringYearly) {
    }
}
