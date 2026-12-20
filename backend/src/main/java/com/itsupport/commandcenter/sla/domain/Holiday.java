package com.itsupport.commandcenter.sla.domain;

import java.time.LocalDate;
import java.time.MonthDay;
import java.util.Objects;

/**
 * A non-working date of a calendar (table {@code sla_calendar_holidays}). A yearly holiday matches
 * the same month and day in every year; a yearly 29 February matches only in leap years.
 */
public record Holiday(LocalDate date, boolean recurringYearly) {

    public Holiday {
        Objects.requireNonNull(date, "date");
    }

    public boolean fallsOn(LocalDate day) {
        return recurringYearly ? MonthDay.from(date).equals(MonthDay.from(day)) : date.equals(day);
    }
}
