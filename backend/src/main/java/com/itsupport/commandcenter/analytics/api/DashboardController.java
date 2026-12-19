package com.itsupport.commandcenter.analytics.api;

import com.itsupport.commandcenter.analytics.api.dto.DashboardResponse;
import com.itsupport.commandcenter.analytics.application.DashboardQueryService;
import com.itsupport.commandcenter.analytics.application.query.DashboardQuery;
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
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Operational dashboard (Doc §3.1). Read-only; every signed-in role may read it. */
@RestController
@RequestMapping("/api/v1/dashboard")
@Tag(name = "Dashboard")
public class DashboardController {

    private final DashboardQueryService dashboards;

    public DashboardController(DashboardQueryService dashboards) {
        this.dashboards = dashboards;
    }

    @GetMapping
    @Operation(summary = "Dashboard figures for a period and priorities",
            description = "Dates are calendar days in the signed-in user's time zone; both are included. "
                    + "Ticket figures count tickets received in the period; resolution figures count "
                    + "resolutions recorded in the period.")
    @ApiResponse(responseCode = "200", description = "Dashboard figures")
    @ApiResponse(responseCode = "400", description = "A date or priority is malformed")
    @ApiResponse(responseCode = "422", description = "The start date is after the end date")
    public ResponseEntity<DashboardResponse> dashboard(
            @AuthenticationPrincipal Jwt principal,
            @Parameter(description = "First day included (yyyy-MM-dd)")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @Parameter(description = "Last day included (yyyy-MM-dd)")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @Parameter(description = "Priority codes to keep, repeatable (P1-P5); none keeps all")
            @RequestParam(name = "priority", required = false)
            List<@Pattern(regexp = "P[1-5]", message = "must be one of P1, P2, P3, P4, P5") String> priorities) {
        DashboardQuery query = new DashboardQuery(UUID.fromString(principal.getSubject()), from, to,
                priorities == null ? null : new HashSet<>(priorities));
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(DashboardResponse.from(dashboards.dashboard(query)));
    }
}
