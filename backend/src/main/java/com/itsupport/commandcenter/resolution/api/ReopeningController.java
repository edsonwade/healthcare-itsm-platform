package com.itsupport.commandcenter.resolution.api;

import com.itsupport.commandcenter.resolution.api.dto.ReopeningDtos.ReopenTicketRequest;
import com.itsupport.commandcenter.resolution.api.dto.ReopeningDtos.ReopenedTicketResponse;
import com.itsupport.commandcenter.resolution.api.dto.ResolutionDtos.CycleResponse;
import com.itsupport.commandcenter.resolution.application.ReopenTicketService;
import com.itsupport.commandcenter.resolution.application.ReopenedTicketQueryService;
import com.itsupport.commandcenter.shared.web.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * Reopening a ticket and the reopened tickets page. Every signed-in role reads; OWNER and ANALYST
 * reopen.
 */
@RestController
@RequestMapping("/api/v1/tickets")
@Tag(name = "Resolutions")
public class ReopeningController {

    private final ReopenTicketService reopening;
    private final ReopenedTicketQueryService queries;

    public ReopeningController(ReopenTicketService reopening, ReopenedTicketQueryService queries) {
        this.reopening = reopening;
        this.queries = queries;
    }

    @GetMapping("/reopened")
    @Operation(summary = "Tickets reopened at least once, latest reopening first", description = "Whatever their "
            + "status is now, archived included. page and size apply; the order is fixed, so sort is ignored.")
    @ApiResponse(responseCode = "200", description = "One page of reopened tickets")
    public PageResponse<ReopenedTicketResponse> reopened(@PageableDefault(size = 20) Pageable pageable) {
        return PageResponse.from(queries.reopened(pageable.getPageNumber(), pageable.getPageSize()),
                ReopenedTicketResponse::from);
    }

    @PostMapping("/{ticketId}/reopenings")
    @Operation(summary = "Reopen a resolved ticket", description = "Moves it to REOPENED and opens a new resolution "
            + "cycle with a full SLA target. Earlier cycles keep their resolutions and SLA results.")
    @ApiResponse(responseCode = "201", description = "Reopened; the body is the new cycle, Location the cycle list")
    @ApiResponse(responseCode = "400", description = "Missing reason or version, or a field too long")
    @ApiResponse(responseCode = "403", description = "Read-only role")
    @ApiResponse(responseCode = "404", description = "No such ticket")
    @ApiResponse(responseCode = "409", description = "Stale version, or the ticket is not resolved")
    public ResponseEntity<CycleResponse> reopen(@PathVariable UUID ticketId,
            @Valid @RequestBody ReopenTicketRequest request) {
        CycleResponse opened = CycleResponse.from(reopening.reopen(request.toCommand(ticketId)));
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/v1/tickets/{id}/resolution-cycles").buildAndExpand(ticketId).toUri();
        return ResponseEntity.created(location).body(opened);
    }
}
