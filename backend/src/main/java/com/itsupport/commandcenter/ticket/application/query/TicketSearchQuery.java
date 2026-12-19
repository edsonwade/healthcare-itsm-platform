package com.itsupport.commandcenter.ticket.application.query;

import java.util.Set;
import java.util.UUID;

/**
 * Filters of the ticket list; every filter is optional. {@code statuses} are {@code TicketStatus}
 * names. Archived tickets are left out unless {@code includeArchived} is set or {@code statuses}
 * asks for ARCHIVED. {@code text} matches the EasyVista reference or the subject,
 * case-insensitively.
 */
public record TicketSearchQuery(
        Set<String> statuses,
        Set<String> priorityCodes,
        UUID categoryId,
        String text,
        boolean includeArchived,
        boolean favoritesOnly) {

    public TicketSearchQuery {
        statuses = statuses == null ? Set.of() : Set.copyOf(statuses);
        priorityCodes = priorityCodes == null ? Set.of() : Set.copyOf(priorityCodes);
        text = text == null || text.isBlank() ? null : text.strip();
    }

    public static TicketSearchQuery all() {
        return new TicketSearchQuery(null, null, null, null, false, false);
    }
}
