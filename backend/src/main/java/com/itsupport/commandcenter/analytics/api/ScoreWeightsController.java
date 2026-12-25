package com.itsupport.commandcenter.analytics.api;

import com.itsupport.commandcenter.analytics.api.dto.PublishScoreWeightsRequest;
import com.itsupport.commandcenter.analytics.application.ScoreConfigCommandService;
import com.itsupport.commandcenter.analytics.application.ScoreConfigQueryService;
import com.itsupport.commandcenter.analytics.application.ScoreConfigView;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Weights of the performance score (ADR-016). Every signed-in role reads them; only the owner
 * publishes. Like SLA policies they are never edited in place: PUT publishes the next version.
 */
@RestController
@RequestMapping("/api/v1/analytics/score-weights")
@Tag(name = "Analytics")
public class ScoreWeightsController {

    private final ScoreConfigQueryService queries;
    private final ScoreConfigCommandService commands;

    public ScoreWeightsController(ScoreConfigQueryService queries, ScoreConfigCommandService commands) {
        this.queries = queries;
        this.commands = commands;
    }

    @GetMapping
    @Operation(summary = "List the score weight versions, newest first")
    @ApiResponse(responseCode = "200", description = "Every version; empty until the owner publishes one")
    public List<ScoreConfigView> versions() {
        return queries.versions();
    }

    @PutMapping
    @Operation(summary = "Publish new score weights (owner only)",
            description = "They count for snapshots added from now on; stored snapshots keep the version they "
                    + "were computed with.")
    @ApiResponse(responseCode = "200", description = "The new active version")
    @ApiResponse(responseCode = "400", description = "A weight is missing or out of range")
    @ApiResponse(responseCode = "403", description = "Not the owner")
    @ApiResponse(responseCode = "409", description = "Other weights were published at the same time")
    @ApiResponse(responseCode = "422", description = "The component weights do not add up to 1")
    public ScoreConfigView publish(@Valid @RequestBody PublishScoreWeightsRequest request) {
        return commands.publish(request.toCommand());
    }
}
