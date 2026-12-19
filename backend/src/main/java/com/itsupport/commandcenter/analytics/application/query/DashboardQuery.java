package com.itsupport.commandcenter.analytics.application.query;

import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;

/**
 * Dashboard filters (Doc §3.1: date and priority filters).
 *
 * @param userId the signed-in user; their time zone turns the dates into instants
 * @param from first day included, or {@code null} for no lower bound
 * @param to last day included, or {@code null} for no upper bound
 * @param priorities priority codes to keep; empty keeps every priority
 */
public record DashboardQuery(UUID userId, LocalDate from, LocalDate to, Set<String> priorities) {

    public DashboardQuery {
        priorities = priorities == null ? Set.of() : Set.copyOf(priorities);
    }
}
