package com.itsupport.commandcenter.sla.domain;

import com.itsupport.commandcenter.shared.error.InvalidArgumentException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.util.Objects;

/**
 * The SLA clock of one policy (SLA_ARCHITECTURE.md §5): how seconds are counted and where a target
 * ends. CALENDAR counts every second; BUSINESS counts only working time of the policy's calendar,
 * through the two {@link BusinessTimeCalculator} primitives. Framework-free and stateless.
 */
public final class SlaDeadlineCalculator {

    private static final BusinessTimeCalculator BUSINESS_TIME = new BusinessTimeCalculator();

    private final SlaTimingMode mode;
    private final SlaCalendar calendar;

    private SlaDeadlineCalculator(SlaTimingMode mode, SlaCalendar calendar) {
        this.mode = mode;
        this.calendar = calendar;
    }

    /**
     * The clock of a policy. A BUSINESS policy needs the engine view of its business calendar; a
     * CALENDAR policy ignores the calendar.
     */
    public static SlaDeadlineCalculator forPolicy(SlaPolicyTerms terms, SlaCalendar calendar) {
        Objects.requireNonNull(terms, "terms");
        if (terms.timingMode() == SlaTimingMode.BUSINESS) {
            return new SlaDeadlineCalculator(SlaTimingMode.BUSINESS, Objects.requireNonNull(calendar,
                    "A BUSINESS policy needs its business calendar"));
        }
        return calendarTime();
    }

    /** Plain elapsed time: used for cycles without a policy, which still record their durations. */
    public static SlaDeadlineCalculator calendarTime() {
        return new SlaDeadlineCalculator(SlaTimingMode.CALENDAR, null);
    }

    public SlaTimingMode mode() {
        return mode;
    }

    /** Counted seconds from {@code from} to {@code to}; negative when {@code to} is before {@code from}. */
    public long elapsedSeconds(Instant from, Instant to) {
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
        return mode == SlaTimingMode.BUSINESS
                ? BUSINESS_TIME.businessSecondsBetween(from, to, calendar)
                : Duration.between(from, to).getSeconds();
    }

    /**
     * The next instant after {@code now} at which a BUSINESS clock starts or stops counting
     * (SLA_ARCHITECTURE.md §6 {@code nextWorkingTransitionAt}), so a client knows when to stop or
     * resume ticking without the calendar. Inside working time it is the end of the current window
     * (the end of the day for a window that runs to 24:00, even when the next day starts at
     * 00:00); outside it is the start of the next working window. {@code null} for a CALENDAR clock,
     * which never stops, and for a calendar without working time.
     */
    public Instant nextWorkingTransition(Instant now) {
        Objects.requireNonNull(now, "now");
        if (mode != SlaTimingMode.BUSINESS || !calendar.hasWorkingTime()) {
            return null;
        }
        ZonedDateTime local = now.atZone(calendar.zone());
        int second = local.toLocalTime().toSecondOfDay();
        LocalDate day = local.toLocalDate();
        if (!calendar.isHoliday(day)) {
            for (WorkingInterval interval : calendar.intervalsOn(day.getDayOfWeek())) {
                if (interval.startSecond() <= second && second < interval.endSecond()) {
                    return interval.endSecond() == WorkingInterval.SECONDS_PER_DAY
                            ? day.plusDays(1).atStartOfDay(calendar.zone()).toInstant()
                            : day.atTime(LocalTime.ofSecondOfDay(interval.endSecond())).atZone(calendar.zone())
                                    .toInstant();
                }
            }
        }
        // Not working now: the first counted second begins where the next working window starts.
        return BUSINESS_TIME.addBusinessSeconds(now, 1, calendar).minusSeconds(1);
    }

    /**
     * Whether this clock counts the second that starts at {@code now}: always for CALENDAR; for
     * BUSINESS only inside a working window. Tells a client whether {@link #nextWorkingTransition}
     * is where its countdown stops (counting now) or resumes (not counting now).
     */
    public boolean isCounting(Instant now) {
        Objects.requireNonNull(now, "now");
        return mode == SlaTimingMode.CALENDAR || elapsedSeconds(now, now.plusSeconds(1)) > 0;
    }

    /** The instant at which {@code seconds} counted seconds have elapsed since {@code start}. */
    public Instant addSeconds(Instant start, long seconds) {
        Objects.requireNonNull(start, "start");
        if (seconds < 0) {
            throw new InvalidArgumentException("sla.seconds.negative", seconds);
        }
        return mode == SlaTimingMode.BUSINESS
                ? BUSINESS_TIME.addBusinessSeconds(start, seconds, calendar)
                : start.plusSeconds(seconds);
    }
}
