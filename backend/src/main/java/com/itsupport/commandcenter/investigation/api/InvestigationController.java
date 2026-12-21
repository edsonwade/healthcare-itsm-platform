package com.itsupport.commandcenter.investigation.api;

import com.itsupport.commandcenter.investigation.api.dto.InvestigationRequests.CompleteInvestigationRequest;
import com.itsupport.commandcenter.investigation.api.dto.InvestigationRequests.RecordInvestigationRequest;
import com.itsupport.commandcenter.investigation.api.dto.InvestigationRequests.UpdateInvestigationRequest;
import com.itsupport.commandcenter.investigation.api.dto.InvestigationResponses.InvestigationResponse;
import com.itsupport.commandcenter.investigation.api.dto.InvestigationResponses.SessionResponse;
import com.itsupport.commandcenter.investigation.api.dto.InvestigationResponses.TimeEntryResponse;
import com.itsupport.commandcenter.investigation.application.InvestigationCommandService;
import com.itsupport.commandcenter.investigation.application.InvestigationQueryService;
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

/**
 * Investigations, their working sessions and the time a ticket spent per Kanban stage
 * (BACKEND_ARCHITECTURE.md §6). Every signed-in role reads; OWNER and ANALYST write.
 */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "Investigations")
public class InvestigationController {

    private final InvestigationQueryService queries;
    private final InvestigationCommandService commands;

    public InvestigationController(InvestigationQueryService queries, InvestigationCommandService commands) {
        this.queries = queries;
        this.commands = commands;
    }

    @GetMapping("/tickets/{ticketId}/investigations")
    @Operation(summary = "The ticket's investigations, oldest first, with their sessions")
    @ApiResponse(responseCode = "200", description = "The investigations")
    @ApiResponse(responseCode = "404", description = "No such ticket")
    public List<InvestigationResponse> forTicket(@PathVariable UUID ticketId) {
        return queries.forTicket(ticketId).stream().map(InvestigationResponse::from).toList();
    }

    @PostMapping("/tickets/{ticketId}/investigations")
    @Operation(summary = "Record an investigation in the ticket's current resolution cycle")
    @ApiResponse(responseCode = "201", description = "Recorded; Location points to it")
    @ApiResponse(responseCode = "400", description = "Missing title or a field too long")
    @ApiResponse(responseCode = "403", description = "Read-only role")
    @ApiResponse(responseCode = "404", description = "No such ticket")
    @ApiResponse(responseCode = "409", description = "Ticket archived, or without a resolution cycle")
    public ResponseEntity<InvestigationResponse> record(@PathVariable UUID ticketId,
            @Valid @RequestBody RecordInvestigationRequest request) {
        InvestigationResponse created = InvestigationResponse.from(commands.record(request.toCommand(ticketId)));
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/v1/investigations/{id}").buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping("/investigations/{id}")
    @Operation(summary = "One investigation with its sessions, active and elapsed time")
    @ApiResponse(responseCode = "200", description = "The investigation")
    @ApiResponse(responseCode = "404", description = "No such investigation")
    public InvestigationResponse investigation(@PathVariable UUID id) {
        return InvestigationResponse.from(queries.investigation(id));
    }

    @PutMapping("/investigations/{id}")
    @Operation(summary = "Change the text of an open investigation", description = "Needs the version last read.")
    @ApiResponse(responseCode = "200", description = "Changed")
    @ApiResponse(responseCode = "400", description = "Missing title or a field too long")
    @ApiResponse(responseCode = "403", description = "Read-only role")
    @ApiResponse(responseCode = "404", description = "No such investigation")
    @ApiResponse(responseCode = "409", description = "Changed since it was read, or completed")
    public InvestigationResponse update(@PathVariable UUID id, @Valid @RequestBody UpdateInvestigationRequest request) {
        return InvestigationResponse.from(commands.update(request.toCommand(id)));
    }

    @PostMapping("/investigations/{id}/completion")
    @Operation(summary = "Complete an investigation", description = "Sessions still running on it stop now.")
    @ApiResponse(responseCode = "200", description = "Completed")
    @ApiResponse(responseCode = "403", description = "Read-only role")
    @ApiResponse(responseCode = "404", description = "No such investigation")
    @ApiResponse(responseCode = "409", description = "Changed since it was read, or already completed")
    public InvestigationResponse complete(@PathVariable UUID id,
            @Valid @RequestBody CompleteInvestigationRequest request) {
        return InvestigationResponse.from(commands.complete(request.toCommand(id)));
    }

    @PostMapping("/investigations/{id}/sessions/start")
    @Operation(summary = "Start or resume working on an investigation",
            description = "A user has at most one running session, on any investigation.")
    @ApiResponse(responseCode = "200", description = "The running session")
    @ApiResponse(responseCode = "403", description = "Read-only role")
    @ApiResponse(responseCode = "404", description = "No such investigation")
    @ApiResponse(responseCode = "409", description = "A session of this user is already running, or completed")
    public SessionResponse start(@PathVariable UUID id) {
        return SessionResponse.from(commands.startSession(id));
    }

    @PostMapping("/investigations/{id}/sessions/pause")
    @Operation(summary = "Pause the signed-in user's running session; start resumes it in a new interval")
    @ApiResponse(responseCode = "200", description = "The paused session")
    @ApiResponse(responseCode = "403", description = "Read-only role")
    @ApiResponse(responseCode = "404", description = "No such investigation")
    @ApiResponse(responseCode = "409", description = "No running session of this user on it")
    public SessionResponse pause(@PathVariable UUID id) {
        return SessionResponse.from(commands.pauseSession(id));
    }

    @PostMapping("/investigations/{id}/sessions/stop")
    @Operation(summary = "Stop the signed-in user's running session")
    @ApiResponse(responseCode = "200", description = "The stopped session")
    @ApiResponse(responseCode = "403", description = "Read-only role")
    @ApiResponse(responseCode = "404", description = "No such investigation")
    @ApiResponse(responseCode = "409", description = "No running session of this user on it")
    public SessionResponse stop(@PathVariable UUID id) {
        return SessionResponse.from(commands.stopSession(id));
    }

    @GetMapping("/investigation-sessions/current")
    @Operation(summary = "The signed-in user's running session, on any investigation")
    @ApiResponse(responseCode = "200", description = "The running session")
    @ApiResponse(responseCode = "204", description = "No running session")
    public ResponseEntity<SessionResponse> currentSession() {
        return queries.currentSession().map(SessionResponse::from).map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @GetMapping("/tickets/{ticketId}/time-entries")
    @Operation(summary = "Time the ticket spent in each Kanban stage, oldest first")
    @ApiResponse(responseCode = "200", description = "One entry per stage visit; the current one is open")
    @ApiResponse(responseCode = "404", description = "No such ticket")
    public List<TimeEntryResponse> timeEntries(@PathVariable UUID ticketId) {
        return queries.timeEntries(ticketId).stream().map(TimeEntryResponse::from).toList();
    }
}
