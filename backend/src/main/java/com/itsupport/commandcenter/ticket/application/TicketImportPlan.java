package com.itsupport.commandcenter.ticket.application;

import java.util.List;
import java.util.UUID;

/**
 * What importing a row would do.
 *
 * @param ticketId      the stored ticket, {@code null} for a new one
 * @param changedFields names of the ticket fields that would change; empty for a new ticket
 * @param notices       what the file says that will not be applied, and why
 */
public record TicketImportPlan(UUID ticketId, TicketImportKind kind, List<String> changedFields,
        List<String> notices) {

    public TicketImportPlan {
        changedFields = List.copyOf(changedFields);
        notices = List.copyOf(notices);
    }
}
