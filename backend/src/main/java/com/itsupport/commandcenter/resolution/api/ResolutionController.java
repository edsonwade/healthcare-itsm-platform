package com.itsupport.commandcenter.resolution.api;

import com.itsupport.commandcenter.resolution.api.dto.ResolutionDtos.CorrectResolutionRequest;
import com.itsupport.commandcenter.resolution.api.dto.ResolutionDtos.CycleResponse;
import com.itsupport.commandcenter.resolution.api.dto.ResolutionDtos.ResolutionResponse;
import com.itsupport.commandcenter.resolution.application.ResolutionCommandService;
import com.itsupport.commandcenter.resolution.application.ResolutionQueryService;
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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * Resolution cycles and immutable resolutions. Resolutions are created by resolving the ticket
 * (status transition to RESOLVED) and are never updated or deleted: there is no PUT, PATCH or
 * DELETE, and a correction is a new row. Every signed-in role reads; OWNER and ANALYST correct.
 */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "Resolutions")
public class ResolutionController {

    private final ResolutionQueryService queries;
    private final ResolutionCommandService commands;

    public ResolutionController(ResolutionQueryService queries, ResolutionCommandService commands) {
        this.queries = queries;
        this.commands = commands;
    }

    @GetMapping("/tickets/{ticketId}/resolution-cycles")
    @Operation(summary = "The ticket's resolution cycles, oldest first, with their resolutions and corrections")
    @ApiResponse(responseCode = "200", description = "The cycles")
    @ApiResponse(responseCode = "404", description = "No such ticket")
    public List<CycleResponse> cycles(@PathVariable UUID ticketId) {
        return queries.cycles(ticketId).stream().map(CycleResponse::from).toList();
    }

    @GetMapping("/resolutions/{id}")
    @Operation(summary = "One resolution row")
    @ApiResponse(responseCode = "200", description = "The resolution")
    @ApiResponse(responseCode = "404", description = "No such resolution")
    public ResolutionResponse resolution(@PathVariable UUID id) {
        return ResolutionResponse.from(queries.resolution(id));
    }

    @PostMapping("/resolutions/{id}/corrections")
    @Operation(summary = "Correct a resolution",
            description = "Records a new row that supersedes this one; the corrected row is never changed.")
    @ApiResponse(responseCode = "201", description = "Recorded; Location points to the new row")
    @ApiResponse(responseCode = "400", description = "Missing summary or a field too long")
    @ApiResponse(responseCode = "403", description = "Read-only role")
    @ApiResponse(responseCode = "404", description = "No such resolution")
    @ApiResponse(responseCode = "409", description = "Already corrected (correct the newest row), or ticket archived")
    public ResponseEntity<ResolutionResponse> correct(@PathVariable UUID id,
            @Valid @RequestBody CorrectResolutionRequest request) {
        ResolutionResponse created = ResolutionResponse.from(commands.correct(request.toCommand(id)));
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/v1/resolutions/{id}").buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }
}
