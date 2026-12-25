package com.itsupport.commandcenter.analytics.application.query;

import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;

/**
 * {@code GetPerformance} with the filters of Doc §3.11.
 *
 * @param userId           reads the dates in this user's time zone
 * @param from             first day; {@code null} for the first of the month of {@code to}
 * @param to               last day, included; {@code null} for today
 * @param priorities       priority codes to keep; {@code null} or empty keeps all
 * @param analystId        responsible analyst, {@code null} for everyone
 * @param categoryId       category or subcategory, {@code null} for all
 * @param resolutionStatus {@code null} for all
 */
public record PerformanceQuery(UUID userId, LocalDate from, LocalDate to, Set<String> priorities, UUID analystId,
        UUID categoryId, ResolutionStatus resolutionStatus) {

    public PerformanceQuery {
        priorities = priorities == null ? Set.of() : Set.copyOf(priorities);
    }

    /** Whether the ticket is resolved now (or was when it was archived). */
    public enum ResolutionStatus {
        RESOLVED,
        UNRESOLVED
    }
}
