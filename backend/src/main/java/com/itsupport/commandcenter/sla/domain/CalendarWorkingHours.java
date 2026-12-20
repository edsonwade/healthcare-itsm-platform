package com.itsupport.commandcenter.sla.domain;

import com.itsupport.commandcenter.shared.persistence.CreationAuditedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.DayOfWeek;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.LastModifiedDate;

/**
 * One working window of a {@link BusinessCalendar} (table {@code sla_calendar_working_hours}).
 * Day of week stored as ISO-8601 1 (Monday) to 7 (Sunday); times as seconds from midnight in the
 * calendar zone. Part of the calendar aggregate: created and removed through it, never on its own.
 * The table has {@code updated_*} audit columns but no {@code version}.
 */
@Entity
@Table(name = "sla_calendar_working_hours")
public class CalendarWorkingHours extends CreationAuditedEntity {

    @Column(name = "day_of_week", nullable = false, updatable = false)
    private int dayOfWeek;

    @Column(name = "start_seconds", nullable = false, updatable = false)
    private int startSeconds;

    @Column(name = "end_seconds", nullable = false, updatable = false)
    private int endSeconds;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @LastModifiedBy
    @Column(name = "updated_by", nullable = false, length = 100)
    private String updatedBy;

    /** For JPA only. */
    protected CalendarWorkingHours() {
    }

    CalendarWorkingHours(UUID id, WorkingInterval interval) {
        super(id);
        this.dayOfWeek = interval.day().getValue();
        this.startSeconds = interval.startSecond();
        this.endSeconds = interval.endSecond();
    }

    public WorkingInterval toInterval() {
        return new WorkingInterval(DayOfWeek.of(dayOfWeek), startSeconds, endSeconds);
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public String getUpdatedBy() {
        return updatedBy;
    }
}
