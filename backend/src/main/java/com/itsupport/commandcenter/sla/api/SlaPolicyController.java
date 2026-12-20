package com.itsupport.commandcenter.sla.api;

import com.itsupport.commandcenter.sla.api.dto.PublishSlaPolicyRequest;
import com.itsupport.commandcenter.sla.application.SlaPolicyCommandService;
import com.itsupport.commandcenter.sla.application.SlaPolicyView;
import com.itsupport.commandcenter.sla.application.SlaQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * SLA policies (BACKEND_ARCHITECTURE.md §4 {@code GET/PUT /sla/policies}). Every signed-in role
 * reads; only the owner publishes or retires versions. A policy is never edited in place: PUT
 * publishes a new version for the priority (and calendar) and retires the previous one.
 */
@RestController
@RequestMapping("/api/v1/sla/policies")
@Tag(name = "SLA")
public class SlaPolicyController {

    private final SlaQueryService queries;
    private final SlaPolicyCommandService commands;

    public SlaPolicyController(SlaQueryService queries, SlaPolicyCommandService commands) {
        this.queries = queries;
        this.commands = commands;
    }

    @GetMapping
    @Operation(summary = "List the SLA policy versions, newest first")
    @ApiResponse(responseCode = "200", description = "Active versions, or every version with includeInactive")
    public List<SlaPolicyView> policies(@RequestParam(defaultValue = "false") boolean includeInactive) {
        return queries.policies(includeInactive);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Read one SLA policy version")
    @ApiResponse(responseCode = "200", description = "The version")
    @ApiResponse(responseCode = "404", description = "No such version")
    public SlaPolicyView policy(@PathVariable UUID id) {
        return queries.policy(id);
    }

    @PutMapping
    @Operation(summary = "Publish a new SLA policy version for a priority (owner only)")
    @ApiResponse(responseCode = "200", description = "The new active version")
    @ApiResponse(responseCode = "400", description = "Invalid fields")
    @ApiResponse(responseCode = "403", description = "Not the owner")
    @ApiResponse(responseCode = "404", description = "Unknown business calendar")
    @ApiResponse(responseCode = "409", description = "Another version was published at the same time")
    @ApiResponse(responseCode = "422", description = "Inconsistent targets or thresholds")
    public SlaPolicyView publish(@Valid @RequestBody PublishSlaPolicyRequest request) {
        return commands.publish(request.toCommand());
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Retire an SLA policy version without replacement (owner only)")
    @ApiResponse(responseCode = "200", description = "The retired version; new cycles of its priority are NOT_CONFIGURED")
    @ApiResponse(responseCode = "403", description = "Not the owner")
    @ApiResponse(responseCode = "404", description = "No such version")
    public SlaPolicyView retire(@PathVariable UUID id) {
        return commands.deactivate(id);
    }
}
