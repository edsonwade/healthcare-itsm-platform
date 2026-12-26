package com.itsupport.commandcenter.sla.domain;

import com.itsupport.commandcenter.shared.error.InvalidArgumentException;
import com.itsupport.commandcenter.shared.error.InvalidStateException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.zone.ZoneRules;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * The two SLA time primitives (SLA_ARCHITECTURE.md §5, ADR-009); everything else in the engine
 * composes them. Framework-free, stateless and thread-safe; works on explicit instants only.
 *
 * <p><b>Business time</b> is real elapsed time inside the calendar's working windows. A window of a
 * date is turned into real instants in the calendar zone:
 * <ul>
 *   <li>its start is the first instant the wall clock shows the start time, its end the last
 *       instant it shows the end time (on a fall-back day a window that contains the repeated
 *       hour lasts one hour longer);</li>
 *   <li>a wall-clock time that does not exist (spring-forward gap) becomes the instant the gap
 *       ends, so the skipped hour is never counted (a window entirely inside the gap is empty).</li>
 * </ul>
 * Holidays have no windows. A window of 00:00-24:00 therefore lasts 23 h or 25 h on DST days.
 *
 * <p>Inverse property: {@code businessSecondsBetween(a, addBusinessSeconds(a, s)) == s} for every
 * {@code s >= 0}, and the deadline is the earliest instant with that property.
 */
public final class BusinessTimeCalculator {

    /** Consecutive days without any working time after which a deadline search gives up. */
    static final int MAX_IDLE_DAYS = 4 * 366;

    /**
     * The instant at which {@code seconds} of business time have elapsed since {@code start}.
     * Zero seconds give {@code start} back, even outside working time.
     *
     * @throws IllegalArgumentException if {@code seconds} is negative
     * @throws IllegalStateException if the calendar has no working hours, or none within
     *         {@value #MAX_IDLE_DAYS} days (for example every date is a holiday)
     */
    public Instant addBusinessSeconds(Instant start, long seconds, SlaCalendar calendar) {
        Objects.requireNonNull(start, "start");
        Objects.requireNonNull(calendar, "calendar");
        if (seconds < 0) {
            throw new InvalidArgumentException("sla.seconds.negative", seconds);
        }
        if (seconds == 0) {
            return start;
        }
        if (!calendar.hasWorkingTime()) {
            throw new InvalidStateException("sla.calendar.no-working-hours");
        }
        Duration remaining = Duration.ofSeconds(seconds);
        // A window of the previous date can still be running at the start (it ends at midnight or later).
        LocalDate day = localDate(start, calendar.zone()).minusDays(1);
        // Never count an instant twice: on a fall-back day adjacent windows can overlap in real time.
        Instant cursor = start;
        int idleDays = 0;
        while (true) {
            List<Span> spans = spans(day, calendar);
            if (spans.isEmpty()) {
                if (++idleDays > MAX_IDLE_DAYS) {
                    throw new InvalidStateException("sla.calendar.no-working-time", MAX_IDLE_DAYS, start);
                }
            } else {
                idleDays = 0;
            }
            for (Span span : spans) {
                Instant from = later(span.start(), cursor);
                if (!span.end().isAfter(from)) {
                    continue;
                }
                Duration available = Duration.between(from, span.end());
                if (remaining.compareTo(available) <= 0) {
                    return from.plus(remaining);
                }
                remaining = remaining.minus(available);
                cursor = span.end();
            }
            day = day.plusDays(1);
        }
    }

    /**
     * Business seconds between two instants (whole seconds, rounded down). Negative when {@code to}
     * is before {@code from}: {@code between(a, b) == -between(b, a)}.
     */
    public long businessSecondsBetween(Instant from, Instant to, SlaCalendar calendar) {
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
        Objects.requireNonNull(calendar, "calendar");
        if (to.isBefore(from)) {
            return -businessSecondsBetween(to, from, calendar);
        }
        if (!calendar.hasWorkingTime()) {
            return 0;
        }
        Duration total = Duration.ZERO;
        Instant cursor = from;   // never count an instant twice (see addBusinessSeconds)
        LocalDate last = localDate(to, calendar.zone());
        for (LocalDate day = localDate(from, calendar.zone()).minusDays(1); !day.isAfter(last);
                day = day.plusDays(1)) {
            for (Span span : spans(day, calendar)) {
                Instant start = later(span.start(), cursor);
                Instant end = span.end().isBefore(to) ? span.end() : to;
                if (end.isAfter(start)) {
                    total = total.plus(Duration.between(start, end));
                    cursor = end;
                }
            }
        }
        return total.getSeconds();
    }

    /** The working windows of one local date as real instants, in time order; none on a holiday. */
    private static List<Span> spans(LocalDate day, SlaCalendar calendar) {
        if (calendar.isHoliday(day)) {
            return List.of();
        }
        List<WorkingInterval> intervals = calendar.intervalsOn(day.getDayOfWeek());
        List<Span> spans = new ArrayList<>(intervals.size());
        LocalDateTime midnight = day.atStartOfDay();
        for (WorkingInterval interval : intervals) {
            Instant start = toInstant(midnight.plusSeconds(interval.startSecond()), calendar.zone(), true);
            Instant end = toInstant(midnight.plusSeconds(interval.endSecond()), calendar.zone(), false);
            if (end.isAfter(start)) {
                spans.add(new Span(start, end));
            }
        }
        return spans;
    }

    /**
     * A wall-clock time in the zone as an instant: in a gap, the end of the gap; in an overlap, the
     * earlier instant for a window start and the later one for a window end.
     */
    static Instant toInstant(LocalDateTime wallClock, ZoneId zone, boolean earliest) {
        ZoneRules rules = zone.getRules();
        List<ZoneOffset> offsets = rules.getValidOffsets(wallClock);
        if (offsets.isEmpty()) {
            return rules.getTransition(wallClock).getInstant();
        }
        // In an overlap the list is [offset before, offset after]; the offset before gives the earlier instant.
        ZoneOffset offset = earliest ? offsets.get(0) : offsets.get(offsets.size() - 1);
        return wallClock.toInstant(offset);
    }

    private static LocalDate localDate(Instant instant, ZoneId zone) {
        return LocalDate.ofInstant(instant, zone);
    }

    private static Instant later(Instant a, Instant b) {
        return a.isAfter(b) ? a : b;
    }

    private record Span(Instant start, Instant end) {
    }
}
