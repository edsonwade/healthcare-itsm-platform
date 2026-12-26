package com.itsupport.commandcenter.sla.domain;

import com.itsupport.commandcenter.shared.error.InvalidArgumentException;
import com.itsupport.commandcenter.shared.persistence.CreationAuditedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.LastModifiedDate;

/**
 * A holiday of a {@link BusinessCalendar} (table {@code sla_calendar_holidays}). Part of the
 * calendar aggregate. The table has {@code updated_*} audit columns but no {@code version}.
 */
@Entity
@Table(name = "sla_calendar_holidays")
public class CalendarHoliday extends CreationAuditedEntity {

    public static final int DESCRIPTION_MAX = 200;

    @Column(name = "holiday_on", nullable = false, updatable = false)
    private LocalDate holidayOn;

    @Column(name = "description", length = DESCRIPTION_MAX)
    private String description;

    @Column(name = "is_recurring_yearly", nullable = false, updatable = false)
    private boolean recurringYearly;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @LastModifiedBy
    @Column(name = "updated_by", nullable = false, length = 100)
    private String updatedBy;

    /** For JPA only. */
    protected CalendarHoliday() {
    }

    CalendarHoliday(UUID id, Holiday holiday, String description) {
        super(id);
        this.holidayOn = holiday.date();
        this.recurringYearly = holiday.recurringYearly();
        this.description = normalize(description);
    }

    public Holiday toHoliday() {
        return new Holiday(holidayOn, recurringYearly);
    }

    public String getDescription() {
        return description;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public String getUpdatedBy() {
        return updatedBy;
    }

    private static String normalize(String description) {
        if (description == null || description.isBlank()) {
            return null;
        }
        String stripped = description.strip();
        if (stripped.length() > DESCRIPTION_MAX) {
            throw new InvalidArgumentException("field.description.length", DESCRIPTION_MAX);
        }
        return stripped;
    }
}
