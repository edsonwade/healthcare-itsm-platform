package com.itsupport.commandcenter.analytics.domain;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;

/** Length of a snapshot's period: a week from Monday, or a calendar month. */
public enum SnapshotPeriodType {
    WEEK {
        @Override
        public LocalDate startOf(LocalDate day) {
            return day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        }

        @Override
        public LocalDate plus(LocalDate start, int periods) {
            return start.plusWeeks(periods);
        }
    },
    MONTH {
        @Override
        public LocalDate startOf(LocalDate day) {
            return day.withDayOfMonth(1);
        }

        @Override
        public LocalDate plus(LocalDate start, int periods) {
            return start.plusMonths(periods);
        }
    };

    /** First day of the period {@code day} is in. */
    public abstract LocalDate startOf(LocalDate day);

    /** Start of the period {@code periods} after (or, negative, before) the one starting at {@code start}. */
    public abstract LocalDate plus(LocalDate start, int periods);

    /** The days of the period starting at {@code start}. */
    public PerformancePeriod periodFrom(LocalDate start) {
        return new PerformancePeriod(start, plus(start, 1).minusDays(1));
    }
}
