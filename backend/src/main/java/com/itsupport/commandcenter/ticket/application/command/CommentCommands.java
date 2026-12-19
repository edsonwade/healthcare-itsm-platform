package com.itsupport.commandcenter.ticket.application.command;

import java.util.UUID;

/** Commands on ticket comments. */
public final class CommentCommands {

    private CommentCommands() {
    }

    public record AddCommentCommand(UUID ticketId, String body) {
    }

    /** {@code expectedVersion} is the comment's version the caller read. */
    public record EditCommentCommand(UUID ticketId, UUID commentId, long expectedVersion, String body) {
    }
}
