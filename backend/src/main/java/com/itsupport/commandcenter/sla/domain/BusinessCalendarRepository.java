package com.itsupport.commandcenter.sla.domain;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Business calendars (aggregate root {@link BusinessCalendar}). */
public interface BusinessCalendarRepository extends JpaRepository<BusinessCalendar, UUID> {

    /** The calendar marked as default, if the owner chose one. */
    Optional<BusinessCalendar> findByDefaultCalendarTrue();

    boolean existsByNameIgnoreCase(String name);
}
