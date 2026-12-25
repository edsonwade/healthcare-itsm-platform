package com.itsupport.commandcenter.importexport.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.time.temporal.TemporalAccessor;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Reads the dates of an import file: ISO 8601, or day/month/year (never month first) with
 * {@code /}, {@code -} or {@code .}. The time is optional. A date without an offset is in the time
 * zone given with the file.
 */
public final class ImportDates {

    private static final List<DateTimeFormatter> LOCAL = Stream.of("uuuu-MM-dd", "d/M/uuuu", "d-M-uuuu", "d.M.uuuu")
            .map(date -> DateTimeFormatter.ofPattern(date + "['T'][' ']['  '][H:mm[:ss[.SSS]]]")
                    .withResolverStyle(ResolverStyle.STRICT))
            .toList();

    private ImportDates() {
    }

    public static Optional<Instant> parse(String text, ZoneId zone) {
        String value = text.strip();
        try {
            return Optional.of(OffsetDateTime.parse(value.replace(' ', 'T')).toInstant());
        } catch (DateTimeParseException noOffset) {
            // One of the local formats, then.
        }
        for (DateTimeFormatter format : LOCAL) {
            try {
                TemporalAccessor parsed = format.parseBest(value, LocalDateTime::from, LocalDate::from);
                LocalDateTime local = parsed instanceof LocalDateTime dateTime
                        ? dateTime : ((LocalDate) parsed).atStartOfDay();
                return Optional.of(local.atZone(zone).toInstant());
            } catch (DateTimeParseException otherFormat) {
                // The next one.
            }
        }
        return Optional.empty();
    }
}
