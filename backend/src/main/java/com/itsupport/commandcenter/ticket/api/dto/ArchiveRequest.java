package com.itsupport.commandcenter.ticket.api.dto;

import com.itsupport.commandcenter.ticket.application.command.ArchiveTicketCommand;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/** Archive or unarchive, with the {@code version} last read and an optional reason and note. */
public record ArchiveRequest(
        @Size(max = 500) String reason,
        @Size(max = 2000) String note,
        @NotNull @PositiveOrZero Long version) {

    public ArchiveTicketCommand toCommand(UUID ticketId) {
        return new ArchiveTicketCommand(ticketId, version, reason, note);
    }
}
