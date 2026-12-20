package com.itsupport.commandcenter.sla.application;

import com.itsupport.commandcenter.shared.error.ConflictException;
import com.itsupport.commandcenter.shared.error.DomainRuleViolationException;
import com.itsupport.commandcenter.shared.error.NotFoundException;
import com.itsupport.commandcenter.shared.id.UuidGenerator;
import com.itsupport.commandcenter.sla.application.command.SaveSlaCalendarCommand;
import com.itsupport.commandcenter.sla.domain.BusinessCalendar;
import com.itsupport.commandcenter.sla.domain.BusinessCalendarRepository;
import com.itsupport.commandcenter.sla.domain.WorkingInterval;
import java.time.DayOfWeek;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Business calendar configuration (owner only, SECURITY_ARCHITECTURE.md §5). Saving replaces the
 * whole calendar: name, zone, default flag, working windows and holidays. Making a calendar the
 * default takes the flag from the previous default (one default at most).
 */
@Service
@Transactional
@PreAuthorize("hasRole('OWNER')")
public class SlaCalendarCommandService {

    private final BusinessCalendarRepository calendars;
    private final UuidGenerator ids;

    public SlaCalendarCommandService(BusinessCalendarRepository calendars, UuidGenerator ids) {
        this.calendars = calendars;
        this.ids = ids;
    }

    public SlaCalendarView create(SaveSlaCalendarCommand command) {
        Objects.requireNonNull(command, "command");
        String name = Objects.requireNonNullElse(command.name(), "");
        if (calendars.existsByNameIgnoreCase(name.strip())) {
            throw new ConflictException("A business calendar named '" + name.strip() + "' already exists.");
        }
        clearOtherDefault(null, command.defaultCalendar());
        BusinessCalendar calendar = rules(() -> BusinessCalendar.create(ids.next(), name, zone(command),
                command.defaultCalendar()));
        fill(calendar, command);
        return save(calendar);
    }

    public SlaCalendarView update(UUID id, SaveSlaCalendarCommand command) {
        Objects.requireNonNull(command, "command");
        BusinessCalendar calendar = calendars.findById(id)
                .orElseThrow(() -> NotFoundException.of("Business calendar", id));
        if (command.expectedVersion() != null && !command.expectedVersion().equals(calendar.getVersion())) {
            throw new ConflictException("The business calendar was changed since it was read. Reload and try again.");
        }
        String name = Objects.requireNonNullElse(command.name(), "").strip();
        if (!name.equalsIgnoreCase(calendar.getName()) && calendars.existsByNameIgnoreCase(name)) {
            throw new ConflictException("A business calendar named '" + name + "' already exists.");
        }
        clearOtherDefault(id, command.defaultCalendar());
        rules(() -> {
            calendar.rename(name);
            calendar.changeZone(zone(command));
            calendar.markDefault(command.defaultCalendar());
            return calendar;
        });
        // Remove the old windows and holidays first: the new ones may reuse the same day and date.
        List.copyOf(calendar.getWorkingHours()).forEach(hours -> calendar.removeWorkingHours(hours.getId()));
        List.copyOf(calendar.getHolidays()).forEach(holiday -> calendar.removeHoliday(holiday.getId()));
        calendars.flush();
        fill(calendar, command);
        return save(calendar);
    }

    private void fill(BusinessCalendar calendar, SaveSlaCalendarCommand command) {
        rules(() -> {
            for (SaveSlaCalendarCommand.WorkingHours hours : Objects.requireNonNullElse(command.workingHours(),
                    List.<SaveSlaCalendarCommand.WorkingHours>of())) {
                DayOfWeek day = DayOfWeek.valueOf(Objects.requireNonNull(hours.day(), "day").strip()
                        .toUpperCase(Locale.ROOT));
                calendar.addWorkingHours(ids.next(), WorkingInterval.of(day, hours.start(), hours.end()));
            }
            for (SaveSlaCalendarCommand.HolidayEntry holiday : Objects.requireNonNullElse(command.holidays(),
                    List.<SaveSlaCalendarCommand.HolidayEntry>of())) {
                calendar.addHoliday(ids.next(), holiday.date(), holiday.description(), holiday.recurringYearly());
            }
            return calendar;
        });
    }

    private SlaCalendarView save(BusinessCalendar calendar) {
        try {
            calendars.saveAndFlush(calendar);
        } catch (DataIntegrityViolationException concurrent) {
            throw new ConflictException("The business calendar could not be saved because it conflicts with another "
                    + "calendar (name or default). Reload and try again.");
        }
        return SlaCalendarView.of(calendar);
    }

    private void clearOtherDefault(UUID keep, boolean becomesDefault) {
        if (!becomesDefault) {
            return;
        }
        calendars.findByDefaultCalendarTrue()
                .filter(current -> !current.getId().equals(keep))
                .ifPresent(current -> {
                    current.markDefault(false);
                    calendars.flush();
                });
    }

    private static String zone(SaveSlaCalendarCommand command) {
        return Objects.requireNonNullElse(command.zoneId(), "");
    }

    private static <T> T rules(java.util.function.Supplier<T> action) {
        try {
            return action.get();
        } catch (IllegalArgumentException | NullPointerException | java.time.DateTimeException invalid) {
            throw new DomainRuleViolationException("Invalid business calendar: " + invalid.getMessage());
        }
    }
}
