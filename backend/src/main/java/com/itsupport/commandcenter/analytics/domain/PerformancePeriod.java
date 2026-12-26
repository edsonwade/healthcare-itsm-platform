package com.itsupport.commandcenter.analytics.domain;

import com.itsupport.commandcenter.shared.error.InvalidArgumentException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.stream.IntStream;

/** Calendar days {@code from} to {@code to}, both included. */
public record PerformancePeriod(LocalDate from, LocalDate to) {

    public PerformancePeriod {
        if (from.isAfter(to)) {
            throw new InvalidArgumentException("performance.period.reversed");
        }
    }

    /** Start of the first day in {@code zone}. */
    public Instant startsAt(ZoneId zone) {
        return from.atStartOfDay(zone).toInstant();
    }

    /** End of the last day in {@code zone} (exclusive). */
    public Instant endsAt(ZoneId zone) {
        return to.plusDays(1).atStartOfDay(zone).toInstant();
    }

    /**
     * The {@code count} periods of the same length just before this one, latest first. Whole months are
     * followed back month by month, anything else by its number of days.
     */
    public List<PerformancePeriod> previous(int count) {
        boolean wholeMonths = from.getDayOfMonth() == 1 && to.plusDays(1).getDayOfMonth() == 1;
        long months = YearMonth.from(from).until(YearMonth.from(to), ChronoUnit.MONTHS) + 1;
        long days = from.until(to, ChronoUnit.DAYS) + 1;
        return IntStream.rangeClosed(1, count)
                .mapToObj(back -> wholeMonths
                        ? new PerformancePeriod(from.minusMonths(months * back),
                                from.minusMonths(months * (back - 1)).minusDays(1))
                        : new PerformancePeriod(from.minusDays(days * back), to.minusDays(days * back)))
                .toList();
    }
}
