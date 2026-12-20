package com.itsupport.commandcenter.sla.domain;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.Objects;

/**
 * One working window of a weekday, in wall-clock time of the calendar's zone, as seconds from
 * midnight: {@code [startSecond, endSecond)} (SLA_ARCHITECTURE.md §3, table
 * {@code sla_calendar_working_hours}). {@code endSecond} may be {@value #SECONDS_PER_DAY}
 * (midnight at the end of the day). A day may have several windows; they must not overlap.
 */
public record WorkingInterval(DayOfWeek day, int startSecond, int endSecond) {

    public static final int SECONDS_PER_DAY = 86_400;

    public WorkingInterval {
        Objects.requireNonNull(day, "day");
        if (startSecond < 0 || endSecond > SECONDS_PER_DAY || startSecond >= endSecond) {
            throw new IllegalArgumentException("A working interval needs 0 <= start < end <= 24:00, got "
                    + startSecond + ".." + endSecond + " s");
        }
    }

    /** From {@code HH:mm} wall-clock times; {@code "24:00"} is accepted as the end of the day. */
    public static WorkingInterval of(DayOfWeek day, String start, String end) {
        return new WorkingInterval(day, secondOfDay(start), secondOfDay(end));
    }

    public long lengthSeconds() {
        return (long) endSecond - startSecond;
    }

    /** Same day and sharing at least one second; touching windows (13:00-14:00 after 09:00-13:00) do not overlap. */
    public boolean overlaps(WorkingInterval other) {
        return day == other.day && startSecond < other.endSecond && other.startSecond < endSecond;
    }

    private static int secondOfDay(String time) {
        Objects.requireNonNull(time, "time");
        if ("24:00".equals(time)) {
            return SECONDS_PER_DAY;
        }
        try {
            return LocalTime.parse(time).toSecondOfDay();
        } catch (DateTimeParseException invalid) {
            throw new IllegalArgumentException("Not a wall-clock time (HH:mm): " + time, invalid);
        }
    }
}
