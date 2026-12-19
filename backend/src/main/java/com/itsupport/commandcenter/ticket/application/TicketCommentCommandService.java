package com.itsupport.commandcenter.ticket.application;

import com.itsupport.commandcenter.shared.error.ConflictException;
import com.itsupport.commandcenter.shared.error.ForbiddenOperationException;
import com.itsupport.commandcenter.shared.error.NotFoundException;
import com.itsupport.commandcenter.shared.id.UuidGenerator;
import com.itsupport.commandcenter.ticket.application.command.CommentCommands.AddCommentCommand;
import com.itsupport.commandcenter.ticket.application.command.CommentCommands.EditCommentCommand;
import com.itsupport.commandcenter.ticket.domain.TicketComment;
import com.itsupport.commandcenter.ticket.domain.TicketCommentRepository;
import com.itsupport.commandcenter.ticket.domain.TicketRepository;
import java.util.Objects;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Personal comments on tickets: OWNER and ANALYST add; only the author edits. */
@Service
@Transactional
@PreAuthorize("hasAnyRole('OWNER', 'ANALYST')")
public class TicketCommentCommandService {

    private final TicketRepository tickets;
    private final TicketCommentRepository comments;
    private final UuidGenerator ids;
    private final CurrentActor actor;

    public TicketCommentCommandService(TicketRepository tickets, TicketCommentRepository comments, UuidGenerator ids,
            CurrentActor actor) {
        this.tickets = tickets;
        this.comments = comments;
        this.ids = ids;
        this.actor = actor;
    }

    public TicketCommentView add(AddCommentCommand command) {
        if (!tickets.existsById(command.ticketId())) {
            throw NotFoundException.of("Ticket", command.ticketId());
        }
        TicketComment comment = comments.saveAndFlush(new TicketComment(ids.next(), command.ticketId(), command.body()));
        return TicketViews.comment(comment);
    }

    /**
     * @throws ForbiddenOperationException (403) when the signed-in user did not write the comment
     * @throws ConflictException (409) when the comment changed since it was read
     */
    public TicketCommentView edit(EditCommentCommand command) {
        TicketComment comment = comments.findByIdAndTicketId(command.commentId(), command.ticketId())
                .orElseThrow(() -> NotFoundException.of("Comment", command.commentId()));
        if (!comment.isWrittenBy(actor.name())) {
            throw new ForbiddenOperationException("Only the author can change a comment.");
        }
        if (!Objects.equals(comment.getVersion(), command.expectedVersion())) {
            throw new ConflictException("The comment was changed by someone else. Reload it and try again.");
        }
        comment.edit(command.body());
        comments.flush();
        return TicketViews.comment(comment);
    }
}
