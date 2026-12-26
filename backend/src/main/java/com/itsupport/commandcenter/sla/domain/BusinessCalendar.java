package com.itsupport.commandcenter.sla.domain;

import com.itsupport.commandcenter.shared.error.InvalidArgumentException;
import com.itsupport.commandcenter.shared.persistence.AuditedEntity;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * A business calendar configured by the owner (table {@code sla_calendars}, SLA_ARCHITECTURE.md
 * §3): name, IANA zone, default flag, weekly working windows and holidays. Aggregate root: windows
 * and holidays are added and removed only here, which keeps the invariants of {@link SlaCalendar}
 * (no overlapping windows, one holiday per date). No calendar or hour is predefined: there are no
 * seed rows and no defaults in code.
 */
@Entity
@Table(name = "sla_calendars")
public class BusinessCalendar extends AuditedEntity {

    public static final int NAME_MAX = 100;
    public static final int ZONE_MAX = 64;

    @Column(name = "name", nullable = false, length = NAME_MAX)
    private String name;

    @Column(name = "zone_id", nullable = false, length = ZONE_MAX)
    private String zoneId;

    @Column(name = "is_default", nullable = false)
    private boolean defaultCalendar;

    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @JoinColumn(name = "calendar_id", nullable = false, updatable = false)
    @OrderBy("dayOfWeek, startSeconds")
    private List<CalendarWorkingHours> workingHours = new ArrayList<>();

    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @JoinColumn(name = "calendar_id", nullable = false, updatable = false)
    @OrderBy("holidayOn")
    private List<CalendarHoliday> holidays = new ArrayList<>();

    /** For JPA only. */
    protected BusinessCalendar() {
    }

    private BusinessCalendar(UUID id, String name, String zoneId, boolean defaultCalendar) {
        super(id);
        rename(name);
        changeZone(zoneId);
        this.defaultCalendar = defaultCalendar;
    }

    /** A new calendar without working hours or holidays. */
    public static BusinessCalendar create(UUID id, String name, String zoneId, boolean defaultCalendar) {
        return new BusinessCalendar(id, name, zoneId, defaultCalendar);
    }

    public void rename(String newName) {
        Objects.requireNonNull(newName, "name");
        String stripped = newName.strip();
        if (stripped.isEmpty() || stripped.length() > NAME_MAX) {
            throw new InvalidArgumentException("field.name.length", NAME_MAX);
        }
        this.name = stripped;
    }

    /** IANA zone id such as {@code Europe/Lisbon}; fixed offsets ({@code Z}, {@code +01:00}) are accepted too. */
    public void changeZone(String newZoneId) {
        Objects.requireNonNull(newZoneId, "zoneId");
        String stripped = newZoneId.strip();
        if (stripped.length() > ZONE_MAX) {
            throw new InvalidArgumentException("sla.calendar.zone.length", ZONE_MAX);
        }
        try {
            this.zoneId = ZoneId.of(stripped).getId();
        } catch (DateTimeException unknown) {
            throw new InvalidArgumentException(unknown, "sla.calendar.zone.unknown", stripped);
        }
    }

    /** Only one calendar may be the default (unique index); the caller clears the previous one first. */
    public void markDefault(boolean isDefault) {
        this.defaultCalendar = isDefault;
    }

    /** Adds a working window; rejected when it overlaps a window of the same day. */
    public CalendarWorkingHours addWorkingHours(UUID id, WorkingInterval interval) {
        Objects.requireNonNull(interval, "interval");
        for (CalendarWorkingHours existing : workingHours) {
            if (existing.toInterval().overlaps(interval)) {
                throw new InvalidArgumentException("sla.calendar.intervals.overlap", existing.toInterval(),
                        interval);
            }
        }
        CalendarWorkingHours hours = new CalendarWorkingHours(id, interval);
        workingHours.add(hours);
        return hours;
    }

    public boolean removeWorkingHours(UUID workingHoursId) {
        return workingHours.removeIf(hours -> Objects.requireNonNull(hours.getId()).equals(Objects.requireNonNull(workingHoursId)));
    }

    /** Adds a holiday; rejected when the calendar already has one on that date. */
    public CalendarHoliday addHoliday(UUID id, LocalDate date, String description, boolean recurringYearly) {
        Holiday holiday = new Holiday(date, recurringYearly);
        for (CalendarHoliday existing : holidays) {
            if (existing.toHoliday().date().equals(date)) {
                throw new InvalidArgumentException("sla.calendar.holiday.duplicate", date);
            }
        }
        CalendarHoliday entry = new CalendarHoliday(id, holiday, description);
        holidays.add(entry);
        return entry;
    }

    public boolean removeHoliday(UUID holidayId) {
        return holidays.removeIf(holiday -> Objects.requireNonNull(holiday.getId()).equals(Objects.requireNonNull(holidayId)));
    }

    /** The engine's view of this calendar. */
    public SlaCalendar toSlaCalendar() {
        return SlaCalendar.of(ZoneId.of(zoneId),
                workingHours.stream().map(CalendarWorkingHours::toInterval).toList(),
                holidays.stream().map(CalendarHoliday::toHoliday).toList());
    }

    public String getName() {
        return name;
    }

    public String getZoneId() {
        return zoneId;
    }

    public boolean isDefaultCalendar() {
        return defaultCalendar;
    }

    public List<CalendarWorkingHours> getWorkingHours() {
        return Collections.unmodifiableList(workingHours);
    }

    public List<CalendarHoliday> getHolidays() {
        return Collections.unmodifiableList(holidays);
    }
}
