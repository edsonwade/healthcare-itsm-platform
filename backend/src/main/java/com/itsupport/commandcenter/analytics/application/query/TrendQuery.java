package com.itsupport.commandcenter.analytics.application.query;

import java.time.LocalDate;
import java.util.UUID;

/**
 * {@code GetTrends}. Snapshots cover every priority and category, so there is no filter for those.
 *
 * @param userId    decides whose trends may be read
 * @param length    {@code null} for months
 * @param from      the first period is the one this day is in; {@code null} for twelve periods
 * @param to        the last period is the one this day is in; {@code null} for the last closed one
 * @param analystId {@code null} for all analysts together (the owner) or oneself (an analyst)
 */
public record TrendQuery(UUID userId, PeriodLength length, LocalDate from, LocalDate to, UUID analystId) {

    public enum PeriodLength {
        WEEK,
        MONTH
    }
}
