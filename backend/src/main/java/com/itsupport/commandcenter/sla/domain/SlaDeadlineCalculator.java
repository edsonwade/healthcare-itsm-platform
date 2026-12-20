package com.itsupport.commandcenter.sla.domain;

import java.time.Duration;
import java.time.Instant;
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

    /** The instant at which {@code seconds} counted seconds have elapsed since {@code start}. */
    public Instant addSeconds(Instant start, long seconds) {
        Objects.requireNonNull(start, "start");
        if (seconds < 0) {
            throw new IllegalArgumentException("seconds must not be negative: " + seconds);
        }
        return mode == SlaTimingMode.BUSINESS
                ? BUSINESS_TIME.addBusinessSeconds(start, seconds, calendar)
                : start.plusSeconds(seconds);
    }
}
