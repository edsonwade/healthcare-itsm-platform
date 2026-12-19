package com.itsupport.commandcenter.ticket.api.dto;

import com.itsupport.commandcenter.ticket.application.command.CommentCommands.AddCommentCommand;
import com.itsupport.commandcenter.ticket.application.command.CommentCommands.EditCommentCommand;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/** Request bodies for ticket comments. */
public final class CommentRequests {

    private CommentRequests() {
    }

    public record AddCommentRequest(@NotBlank @Size(max = 10_000) String body) {

        public AddCommentCommand toCommand(UUID ticketId) {
            return new AddCommentCommand(ticketId, body);
        }
    }

    public record EditCommentRequest(
            @NotBlank @Size(max = 10_000) String body,
            @NotNull @PositiveOrZero Long version) {

        public EditCommentCommand toCommand(UUID ticketId, UUID commentId) {
            return new EditCommentCommand(ticketId, commentId, version, body);
        }
    }
}
