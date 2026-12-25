package com.itsupport.commandcenter.analytics.api;

import com.itsupport.commandcenter.analytics.application.PerformanceQueryService;
import com.itsupport.commandcenter.analytics.application.PerformanceSnapshotJob;
import com.itsupport.commandcenter.analytics.application.PerformanceTrendQueryService;
import com.itsupport.commandcenter.analytics.application.PerformanceTrendView;
import com.itsupport.commandcenter.analytics.application.PerformanceView;
import com.itsupport.commandcenter.analytics.application.SnapshotCommandService;
import com.itsupport.commandcenter.analytics.application.query.PerformanceQuery;
import com.itsupport.commandcenter.analytics.application.query.PerformanceQuery.ResolutionStatus;
import com.itsupport.commandcenter.analytics.application.query.TrendQuery;
import com.itsupport.commandcenter.analytics.application.query.TrendQuery.PeriodLength;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Pattern;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Performance figures, score and trends (Doc §3.11, §3.12). The owner reads everyone's, an analyst
 * only their own, a viewer none.
 */
@RestController
@RequestMapping("/api/v1/analytics")
@Tag(name = "Analytics")
public class PerformanceController {

    private final PerformanceQueryService performance;
    private final PerformanceTrendQueryService trends;
    private final SnapshotCommandService snapshots;

    public PerformanceController(PerformanceQueryService performance, PerformanceTrendQueryService trends,
            SnapshotCommandService snapshots) {
        this.performance = performance;
        this.trends = trends;
        this.snapshots = snapshots;
    }

    @GetMapping("/performance")
    @Operation(summary = "Performance figures and explainable score of a period",
            description = "Computed now, with the weights in force. Dates are calendar days in the signed-in "
                    + "user's time zone; both are included. By default the running month until today.")
    @ApiResponse(responseCode = "200", description = "The figures; the score is null until weights are published")
    @ApiResponse(responseCode = "400", description = "A parameter is malformed")
    @ApiResponse(responseCode = "403", description = "A viewer, or an analyst asking for someone else")
    @ApiResponse(responseCode = "422", description = "The start date is after the end date, or over 5 years")
    public ResponseEntity<PerformanceView> performance(
            @AuthenticationPrincipal Jwt principal,
            @Parameter(description = "First day included (yyyy-MM-dd)")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @Parameter(description = "Last day included (yyyy-MM-dd)")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @Parameter(description = "Priority codes to keep, repeatable (P1-P5); none keeps all")
            @RequestParam(name = "priority", required = false)
            List<@Pattern(regexp = "P[1-5]", message = "must be one of P1, P2, P3, P4, P5") String> priorities,
            @RequestParam(required = false) UUID analystId,
            @Parameter(description = "Category or subcategory")
            @RequestParam(required = false) UUID categoryId,
            @RequestParam(required = false) ResolutionStatus resolutionStatus) {
        return fresh(performance.performance(new PerformanceQuery(userId(principal), from, to,
                priorities == null ? null : new HashSet<>(priorities), analystId, categoryId, resolutionStatus)));
    }

    @GetMapping("/trends")
    @Operation(summary = "Weekly or monthly results and their direction",
            description = "Read from the stored snapshots of closed periods, which are never computed again. They "
                    + "cover every priority and category. By default the last twelve closed months.")
    @ApiResponse(responseCode = "200", description = "The stored periods, oldest first")
    @ApiResponse(responseCode = "400", description = "A parameter is malformed")
    @ApiResponse(responseCode = "403", description = "A viewer, or an analyst asking for someone else")
    @ApiResponse(responseCode = "422", description = "The start date is after the end date, or over 5 years")
    public ResponseEntity<PerformanceTrendView> trends(
            @AuthenticationPrincipal Jwt principal,
            @Parameter(description = "Length of the periods") @RequestParam(defaultValue = "MONTH") PeriodLength period,
            @Parameter(description = "A day of the first period (yyyy-MM-dd)")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @Parameter(description = "A day of the last period (yyyy-MM-dd)")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) UUID analystId) {
        return fresh(trends.trends(new TrendQuery(userId(principal), period, from, to, analystId)));
    }

    @PostMapping("/snapshots")
    @Operation(summary = "Add the missing snapshots now (owner only)",
            description = "The nightly job on demand: the last twelve closed weeks and months, with the weights in "
                    + "force. Periods that have a snapshot are left as they are.")
    @ApiResponse(responseCode = "200", description = "How many were added, and how many failed")
    @ApiResponse(responseCode = "403", description = "Not the owner")
    public PerformanceSnapshotJob.Result addMissingSnapshots() {
        return snapshots.addMissing();
    }

    private static UUID userId(Jwt principal) {
        return UUID.fromString(principal.getSubject());
    }

    private static <T> ResponseEntity<T> fresh(T body) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
    }
}
