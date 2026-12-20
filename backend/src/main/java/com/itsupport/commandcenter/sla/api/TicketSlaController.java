package com.itsupport.commandcenter.sla.api;

import com.itsupport.commandcenter.sla.application.SlaQueryService;
import com.itsupport.commandcenter.sla.application.TicketSlaView;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * The live SLA of a ticket (SLA_ARCHITECTURE.md §6): what the countdown needs, computed now, with
 * the server time so the client can correct its own clock. Every signed-in role reads.
 */
@RestController
@Tag(name = "SLA")
public class TicketSlaController {

    private final SlaQueryService queries;

    public TicketSlaController(SlaQueryService queries) {
        this.queries = queries;
    }

    @GetMapping("/api/v1/tickets/{id}/sla")
    @Operation(summary = "Read the SLA of a ticket: current cycle (live) and earlier cycles")
    @ApiResponse(responseCode = "200", description = "The SLA; current is null when no cycle has started")
    @ApiResponse(responseCode = "404", description = "No such ticket")
    public TicketSlaView sla(@PathVariable UUID id) {
        return queries.ticketSla(id);
    }
}
