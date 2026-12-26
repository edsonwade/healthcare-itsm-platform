package com.itsupport.commandcenter.sla.domain;

import com.itsupport.commandcenter.shared.error.InvalidArgumentException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * A business calendar as the SLA engine sees it (SLA_ARCHITECTURE.md §3): an IANA zone, the weekly
 * working windows in that zone's wall-clock time, and the holidays. Immutable and framework-free;
 * built from the {@link BusinessCalendar} entity or directly in tests.
 *
 * <p>Invariants: windows of the same day do not overlap; no two holidays share a date.
 */
public final class SlaCalendar {

    private static final Comparator<WorkingInterval> BY_DAY_AND_START = Comparator
            .comparing(WorkingInterval::day).thenComparingInt(WorkingInterval::startSecond);

    private final ZoneId zone;
    private final List<WorkingInterval> intervals;
    private final Map<DayOfWeek, List<WorkingInterval>> intervalsByDay;
    private final List<Holiday> holidays;

    private SlaCalendar(ZoneId zone, List<WorkingInterval> intervals, List<Holiday> holidays) {
        this.zone = zone;
        this.intervals = intervals;
        this.holidays = holidays;
        Map<DayOfWeek, List<WorkingInterval>> byDay = new EnumMap<>(DayOfWeek.class);
        for (DayOfWeek day : DayOfWeek.values()) {
            byDay.put(day, intervals.stream().filter(interval -> interval.day() == day).toList());
        }
        this.intervalsByDay = byDay;
    }

    public static SlaCalendar of(ZoneId zone, Collection<WorkingInterval> intervals, Collection<Holiday> holidays) {
        Objects.requireNonNull(zone, "zone");
        List<WorkingInterval> sorted = intervals.stream().sorted(BY_DAY_AND_START).toList();
        for (int i = 1; i < sorted.size(); i++) {
            if (sorted.get(i - 1).overlaps(sorted.get(i))) {
                throw new InvalidArgumentException("sla.calendar.intervals.overlap", sorted.get(i - 1),
                        sorted.get(i));
            }
        }
        List<Holiday> days = List.copyOf(holidays);
        if (days.stream().map(Holiday::date).distinct().count() != days.size()) {
            throw new InvalidArgumentException("sla.calendar.holidays.shared-date");
        }
        return new SlaCalendar(zone, sorted, days);
    }

    public ZoneId zone() {
        return zone;
    }

    /** All windows, sorted by day of week (Monday first) and start time. */
    public List<WorkingInterval> intervals() {
        return intervals;
    }

    /** The windows of one weekday, sorted by start time; empty on a non-working weekday. */
    public List<WorkingInterval> intervalsOn(DayOfWeek day) {
        return intervalsByDay.get(day);
    }

    public List<Holiday> holidays() {
        return holidays;
    }

    public boolean isHoliday(LocalDate day) {
        for (Holiday holiday : holidays) {
            if (holiday.fallsOn(day)) {
                return true;
            }
        }
        return false;
    }

    /** False when no window is configured: business time never advances. */
    public boolean hasWorkingTime() {
        return !intervals.isEmpty();
    }
}
