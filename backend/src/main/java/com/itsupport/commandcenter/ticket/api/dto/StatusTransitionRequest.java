package com.itsupport.commandcenter.ticket.api.dto;

import com.itsupport.commandcenter.ticket.application.command.ChangeTicketStatusCommand;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/** A Kanban move or status change; {@code reason} is required to reopen. */
public record StatusTransitionRequest(
        @NotNull @Pattern(regexp = STATUSES, message = "must be a ticket status") String target,
        @Size(max = 500) String reason,
        @Size(max = 2000) String note,
        @NotNull @PositiveOrZero Long version) {

    /** The lifecycle states (APPLICATION_ARCHITECTURE.md §3). */
    public static final String STATUSES = "NEW|TO_DO|IN_PROGRESS|WAITING|RESOLVED|REOPENED|ARCHIVED";

    public ChangeTicketStatusCommand toCommand(UUID ticketId) {
        return ChangeTicketStatusCommand.of(ticketId, version, target, reason, note);
    }
}
