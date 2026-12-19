package com.itsupport.commandcenter.ticket.api;

import com.itsupport.commandcenter.ticket.api.dto.CommentRequests.AddCommentRequest;
import com.itsupport.commandcenter.ticket.api.dto.CommentRequests.EditCommentRequest;
import com.itsupport.commandcenter.ticket.api.dto.TicketResponses.CommentResponse;
import com.itsupport.commandcenter.ticket.application.TicketCommentCommandService;
import com.itsupport.commandcenter.ticket.application.TicketQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/** Personal comments on a ticket. Every signed-in role reads; OWNER and ANALYST add; the author edits. */
@RestController
@RequestMapping("/api/v1/tickets/{ticketId}/comments")
@Tag(name = "Tickets")
public class TicketCommentController {

    private final TicketQueryService queries;
    private final TicketCommentCommandService commands;

    public TicketCommentController(TicketQueryService queries, TicketCommentCommandService commands) {
        this.queries = queries;
        this.commands = commands;
    }

    @GetMapping
    @Operation(summary = "The ticket's comments, oldest first")
    @ApiResponse(responseCode = "200", description = "The comments")
    @ApiResponse(responseCode = "404", description = "No such ticket")
    public List<CommentResponse> comments(@PathVariable UUID ticketId) {
        return queries.comments(ticketId).stream().map(CommentResponse::from).toList();
    }

    @PostMapping
    @Operation(summary = "Add a comment")
    @ApiResponse(responseCode = "201", description = "Added; Location points to it")
    @ApiResponse(responseCode = "400", description = "Empty or too long")
    @ApiResponse(responseCode = "403", description = "Read-only role")
    @ApiResponse(responseCode = "404", description = "No such ticket")
    public ResponseEntity<CommentResponse> add(@PathVariable UUID ticketId,
            @Valid @RequestBody AddCommentRequest request) {
        CommentResponse created = CommentResponse.from(commands.add(request.toCommand(ticketId)));
        URI location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @PutMapping("/{commentId}")
    @Operation(summary = "Change a comment (author only)", description = "Needs the version last read.")
    @ApiResponse(responseCode = "200", description = "Changed")
    @ApiResponse(responseCode = "400", description = "Empty or too long")
    @ApiResponse(responseCode = "403", description = "Not the author, or read-only role")
    @ApiResponse(responseCode = "404", description = "No such ticket or comment")
    @ApiResponse(responseCode = "409", description = "Changed since it was read")
    public CommentResponse edit(@PathVariable UUID ticketId, @PathVariable UUID commentId,
            @Valid @RequestBody EditCommentRequest request) {
        return CommentResponse.from(commands.edit(request.toCommand(ticketId, commentId)));
    }
}
