package com.itsupport.commandcenter.ticket.api;

import com.itsupport.commandcenter.shared.error.InvalidRequestException;
import com.itsupport.commandcenter.shared.web.PageResponse;
import com.itsupport.commandcenter.ticket.api.dto.ArchiveRequest;
import com.itsupport.commandcenter.ticket.api.dto.ExtractTextRequest;
import com.itsupport.commandcenter.ticket.api.dto.ExtractTextResponse;
import com.itsupport.commandcenter.ticket.api.dto.RegisterTicketRequest;
import com.itsupport.commandcenter.ticket.api.dto.StatusTransitionRequest;
import com.itsupport.commandcenter.ticket.api.dto.TicketResponses.StatusHistoryResponse;
import com.itsupport.commandcenter.ticket.api.dto.TicketResponses.TicketResponse;
import com.itsupport.commandcenter.ticket.api.dto.TicketResponses.TicketSummaryResponse;
import com.itsupport.commandcenter.ticket.api.dto.UpdateTicketRequest;
import com.itsupport.commandcenter.ticket.application.FavoriteCommandService;
import com.itsupport.commandcenter.ticket.application.TextExtractionService;
import com.itsupport.commandcenter.ticket.application.TicketCommandService;
import com.itsupport.commandcenter.ticket.application.TicketQueryService;
import com.itsupport.commandcenter.ticket.application.query.TicketSearchQuery;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * Tickets: list, registration (quick or full), update, lifecycle transitions, archive and
 * favorites. Every signed-in role reads; OWNER and ANALYST write. Tickets are archived, never
 * deleted: there is no DELETE on a ticket (405).
 */
@RestController
@RequestMapping("/api/v1/tickets")
@Tag(name = "Tickets")
public class TicketController {

    /** Sort properties the list offers. */
    static final Set<String> SORTABLE = Set.of("receivedAt", "updatedAt", "createdAt", "priorityCode", "status",
            "subject", "easyvistaReference");

    private final TicketQueryService queries;
    private final TicketCommandService commands;
    private final FavoriteCommandService favorites;
    private final TextExtractionService extraction;

    public TicketController(TicketQueryService queries, TicketCommandService commands,
            FavoriteCommandService favorites, TextExtractionService extraction) {
        this.queries = queries;
        this.commands = commands;
        this.favorites = favorites;
        this.extraction = extraction;
    }

    @GetMapping
    @Operation(summary = "List tickets", description = "Paginated (page, size up to 200, sort). Archived tickets "
            + "are hidden unless includeArchived=true or status=ARCHIVED. Sort by " + "receivedAt, updatedAt, "
            + "createdAt, priorityCode, status, subject or easyvistaReference; default receivedAt,desc.")
    @ApiResponse(responseCode = "200", description = "One page of tickets")
    @ApiResponse(responseCode = "400", description = "Invalid filter or sort")
    public PageResponse<TicketSummaryResponse> list(
            @Parameter(description = "Statuses to include (repeatable)")
            @RequestParam(required = false) List<@Pattern(regexp = StatusTransitionRequest.STATUSES) String> status,
            @Parameter(description = "Priority codes to include (repeatable)")
            @RequestParam(required = false) List<@Pattern(regexp = "P[1-5]") String> priority,
            @RequestParam(required = false) UUID categoryId,
            @Parameter(description = "Text in the EasyVista reference or the subject")
            @RequestParam(required = false) @Size(max = 100) String q,
            @RequestParam(defaultValue = "false") boolean includeArchived,
            @Parameter(description = "Only the signed-in user's favorites")
            @RequestParam(defaultValue = "false") boolean favorites,
            @PageableDefault(size = 20, sort = "receivedAt", direction = Sort.Direction.DESC) Pageable pageable) {
        for (Sort.Order order : pageable.getSort()) {
            if (!SORTABLE.contains(order.getProperty())) {
                throw new InvalidRequestException("ticket.sort.unsupported", order.getProperty());
            }
        }
        TicketSearchQuery query = new TicketSearchQuery(status == null ? null : Set.copyOf(status),
                priority == null ? null : Set.copyOf(priority), categoryId, q, includeArchived, favorites);
        return PageResponse.from(queries.search(query, pageable), TicketSummaryResponse::from);
    }

    @PostMapping
    @Operation(summary = "Register a ticket", description = "Quick registration needs only easyVistaReference, "
            + "subject, priorityCode and receivedAt. The ticket starts in NEW.")
    @ApiResponse(responseCode = "201", description = "Registered; Location points to it")
    @ApiResponse(responseCode = "400", description = "Invalid fields")
    @ApiResponse(responseCode = "403", description = "Read-only role")
    @ApiResponse(responseCode = "409", description = "The EasyVista reference is already registered")
    @ApiResponse(responseCode = "422", description = "Invalid classification or unknown tag")
    public ResponseEntity<TicketResponse> register(@Valid @RequestBody RegisterTicketRequest request) {
        TicketResponse created = TicketResponse.from(commands.register(request.toCommand()));
        URI location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @PostMapping("/extract-text")
    @Operation(summary = "Extract proposed ticket values from pasted text",
            description = "Fixed local rules (regex). Every field that the patterns do not match is null. "
                    + "Nothing is saved; the user reviews and confirms (TASK-054).")
    @ApiResponse(responseCode = "200", description = "Proposed values")
    @ApiResponse(responseCode = "400", description = "No text")
    public ExtractTextResponse extractText(@Valid @RequestBody ExtractTextRequest request) {
        return ExtractTextResponse.from(extraction.extract(request.text()));
    }

    @GetMapping("/{id}")
    @Operation(summary = "One ticket with its tags and the statuses it can move to")
    @ApiResponse(responseCode = "200", description = "The ticket")
    @ApiResponse(responseCode = "404", description = "No such ticket")
    public TicketResponse ticket(@PathVariable UUID id) {
        return TicketResponse.from(queries.ticket(id));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Replace the editable fields and tags", description = "Needs the version last read. "
            + "The status changes through status-transitions only.")
    @ApiResponse(responseCode = "200", description = "Updated")
    @ApiResponse(responseCode = "400", description = "Invalid fields")
    @ApiResponse(responseCode = "403", description = "Read-only role")
    @ApiResponse(responseCode = "404", description = "No such ticket")
    @ApiResponse(responseCode = "409", description = "Changed since it was read, archived, or reference in use")
    @ApiResponse(responseCode = "422", description = "Invalid classification or unknown tag")
    public TicketResponse update(@PathVariable UUID id, @Valid @RequestBody UpdateTicketRequest request) {
        return TicketResponse.from(commands.update(request.toCommand(id)));
    }

    @PostMapping("/{id}/status-transitions")
    @Operation(summary = "Move a ticket to another status (Kanban move)", description = "Follows the lifecycle "
            + "table; writes a status history row. A reason is required to reopen.")
    @ApiResponse(responseCode = "200", description = "Moved")
    @ApiResponse(responseCode = "400", description = "Invalid fields")
    @ApiResponse(responseCode = "403", description = "Read-only role")
    @ApiResponse(responseCode = "404", description = "No such ticket")
    @ApiResponse(responseCode = "409", description = "Not allowed from the current status, or changed since read")
    @ApiResponse(responseCode = "422", description = "Reopening without a reason")
    public TicketResponse changeStatus(@PathVariable UUID id, @Valid @RequestBody StatusTransitionRequest request) {
        return TicketResponse.from(commands.changeStatus(request.toCommand(id)));
    }

    @PostMapping("/{id}/archive")
    @Operation(summary = "Archive a ticket (instead of deleting it)", description = "From NEW, TO_DO or RESOLVED.")
    @ApiResponse(responseCode = "200", description = "Archived")
    @ApiResponse(responseCode = "403", description = "Read-only role")
    @ApiResponse(responseCode = "404", description = "No such ticket")
    @ApiResponse(responseCode = "409", description = "Not archivable from the current status, or changed since read")
    public TicketResponse archive(@PathVariable UUID id, @Valid @RequestBody ArchiveRequest request) {
        return TicketResponse.from(commands.archive(request.toCommand(id)));
    }

    @PostMapping("/{id}/unarchive")
    @Operation(summary = "Restore an archived ticket to the status it had before")
    @ApiResponse(responseCode = "200", description = "Restored")
    @ApiResponse(responseCode = "403", description = "Read-only role")
    @ApiResponse(responseCode = "404", description = "No such ticket")
    @ApiResponse(responseCode = "409", description = "Not archived, or changed since read")
    public TicketResponse unarchive(@PathVariable UUID id, @Valid @RequestBody ArchiveRequest request) {
        return TicketResponse.from(commands.unarchive(request.toCommand(id)));
    }

    @GetMapping("/{id}/status-history")
    @Operation(summary = "The ticket's status history, oldest first (registration first)")
    @ApiResponse(responseCode = "200", description = "The history")
    @ApiResponse(responseCode = "404", description = "No such ticket")
    public List<StatusHistoryResponse> statusHistory(@PathVariable UUID id) {
        return queries.statusHistory(id).stream().map(StatusHistoryResponse::from).toList();
    }

    @PutMapping("/{id}/favorite")
    @Operation(summary = "Mark the ticket as one of the signed-in user's favorites (idempotent)")
    @ApiResponse(responseCode = "204", description = "Marked")
    @ApiResponse(responseCode = "403", description = "Read-only role")
    @ApiResponse(responseCode = "404", description = "No such ticket")
    public ResponseEntity<Void> markFavorite(@PathVariable UUID id) {
        favorites.markFavorite(id);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{id}/favorite")
    @Operation(summary = "Remove the ticket from the signed-in user's favorites (idempotent)")
    @ApiResponse(responseCode = "204", description = "Removed")
    @ApiResponse(responseCode = "403", description = "Read-only role")
    @ApiResponse(responseCode = "404", description = "No such ticket")
    public ResponseEntity<Void> unmarkFavorite(@PathVariable UUID id) {
        favorites.unmarkFavorite(id);
        return ResponseEntity.noContent().build();
    }
}
