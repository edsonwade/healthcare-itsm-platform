package com.itsupport.commandcenter.resolution.application.command;

import java.util.UUID;

/**
 * Reopens a resolved ticket. {@code expectedVersion} is the ticket version the caller read (a stale
 * one → 409); {@code reason} is required, {@code note} is optional.
 */
public record ReopenTicketCommand(UUID ticketId, long expectedVersion, String reason, String note) {
}
