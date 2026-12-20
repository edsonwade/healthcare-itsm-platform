package com.itsupport.commandcenter.sla.api;

import com.itsupport.commandcenter.sla.api.dto.SaveSlaCalendarRequest;
import com.itsupport.commandcenter.sla.application.SlaCalendarCommandService;
import com.itsupport.commandcenter.sla.application.SlaCalendarView;
import com.itsupport.commandcenter.sla.application.SlaQueryService;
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
 * Business calendars (BACKEND_ARCHITECTURE.md §4 {@code GET/PUT /sla/calendars/{id}}). Every
 * signed-in role reads; only the owner creates or saves. No calendar is predefined.
 */
@RestController
@RequestMapping("/api/v1/sla/calendars")
@Tag(name = "SLA")
public class SlaCalendarController {

    private final SlaQueryService queries;
    private final SlaCalendarCommandService commands;

    public SlaCalendarController(SlaQueryService queries, SlaCalendarCommandService commands) {
        this.queries = queries;
        this.commands = commands;
    }

    @GetMapping
    @Operation(summary = "List the business calendars by name")
    @ApiResponse(responseCode = "200", description = "The calendars with their windows and holidays")
    public List<SlaCalendarView> calendars() {
        return queries.calendars();
    }

    @GetMapping("/{id}")
    @Operation(summary = "Read one business calendar")
    @ApiResponse(responseCode = "200", description = "The calendar")
    @ApiResponse(responseCode = "404", description = "No such calendar")
    public SlaCalendarView calendar(@PathVariable UUID id) {
        return queries.calendar(id);
    }

    @PostMapping
    @Operation(summary = "Create a business calendar (owner only)")
    @ApiResponse(responseCode = "201", description = "Created; Location points to it")
    @ApiResponse(responseCode = "400", description = "Invalid fields")
    @ApiResponse(responseCode = "403", description = "Not the owner")
    @ApiResponse(responseCode = "409", description = "The name is already used")
    @ApiResponse(responseCode = "422", description = "Overlapping windows, duplicate holiday or unknown zone")
    public ResponseEntity<SlaCalendarView> create(@Valid @RequestBody SaveSlaCalendarRequest request) {
        SlaCalendarView created = commands.create(request.toCommand());
        URI location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Save a business calendar: replaces its windows and holidays (owner only)")
    @ApiResponse(responseCode = "200", description = "Saved")
    @ApiResponse(responseCode = "400", description = "Invalid fields")
    @ApiResponse(responseCode = "403", description = "Not the owner")
    @ApiResponse(responseCode = "404", description = "No such calendar")
    @ApiResponse(responseCode = "409", description = "Name already used, or changed since it was read")
    @ApiResponse(responseCode = "422", description = "Overlapping windows, duplicate holiday or unknown zone")
    public SlaCalendarView update(@PathVariable UUID id, @Valid @RequestBody SaveSlaCalendarRequest request) {
        return commands.update(id, request.toCommand());
    }
}
