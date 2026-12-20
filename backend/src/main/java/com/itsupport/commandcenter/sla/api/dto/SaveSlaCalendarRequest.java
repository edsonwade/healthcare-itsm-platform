package com.itsupport.commandcenter.sla.api.dto;

import com.itsupport.commandcenter.sla.application.command.SaveSlaCalendarCommand;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;

/**
 * The whole content of a business calendar. Overlapping windows, duplicate holiday dates and
 * unknown zones are domain rules (422).
 *
 * @param version the version that was read; required on update (409 when it changed), ignored on create
 */
public record SaveSlaCalendarRequest(
        @NotBlank @Size(max = 100) String name,
        @NotBlank @Size(max = 64) String zoneId,
        @NotNull Boolean defaultCalendar,
        @NotNull @Size(max = 70) List<@NotNull @Valid WorkingHours> workingHours,
        @NotNull @Size(max = 400) List<@NotNull @Valid Holiday> holidays,
        Long version) {

    private static final String TIME = "([01][0-9]|2[0-3]):[0-5][0-9]|24:00";
    private static final String TIME_MESSAGE = "must be HH:mm (24:00 for end of day)";

    public record WorkingHours(
            @NotBlank @Pattern(regexp = "MONDAY|TUESDAY|WEDNESDAY|THURSDAY|FRIDAY|SATURDAY|SUNDAY",
                    message = "must be a day of the week (MONDAY to SUNDAY)") String day,
            @NotBlank @Pattern(regexp = TIME, message = TIME_MESSAGE) String start,
            @NotBlank @Pattern(regexp = TIME, message = TIME_MESSAGE) String end) {
    }

    public record Holiday(@NotNull LocalDate date, @Size(max = 200) String description, boolean recurringYearly) {
    }

    public SaveSlaCalendarCommand toCommand() {
        return new SaveSlaCalendarCommand(name, zoneId, defaultCalendar,
                workingHours.stream().map(h -> new SaveSlaCalendarCommand.WorkingHours(h.day(), h.start(), h.end()))
                        .toList(),
                holidays.stream().map(h -> new SaveSlaCalendarCommand.HolidayEntry(h.date(), h.description(),
                        h.recurringYearly())).toList(),
                version);
    }
}
