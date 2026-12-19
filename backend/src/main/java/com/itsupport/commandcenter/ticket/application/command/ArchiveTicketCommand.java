package com.itsupport.commandcenter.ticket.application.command;

import java.util.UUID;

/** Archives or unarchives a ticket, with the version the caller read and an optional reason/note. */
public record ArchiveTicketCommand(UUID ticketId, long expectedVersion, String reason, String note) {
}
