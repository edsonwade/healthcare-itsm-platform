package com.itsupport.commandcenter.catalog.api;

import com.itsupport.commandcenter.catalog.api.dto.PriorityResponse;
import com.itsupport.commandcenter.catalog.application.CatalogQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Pattern;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The fixed priorities P1-P5. Read-only: no endpoint changes them. */
@RestController
@RequestMapping("/api/v1/priorities")
@Tag(name = "Catalog")
public class PriorityController {

    private final CatalogQueryService catalog;

    public PriorityController(CatalogQueryService catalog) {
        this.catalog = catalog;
    }

    @GetMapping
    @Operation(summary = "List the priorities P1-P5, most urgent first")
    @ApiResponse(responseCode = "200", description = "The five priorities")
    public List<PriorityResponse> priorities() {
        return catalog.priorities().stream().map(PriorityResponse::from).toList();
    }

    @GetMapping("/{code}")
    @Operation(summary = "Read one priority by its code")
    @ApiResponse(responseCode = "200", description = "The priority")
    @ApiResponse(responseCode = "400", description = "The code is not P1-P5")
    public PriorityResponse priority(
            @PathVariable @Pattern(regexp = "P[1-5]", message = "must be one of P1, P2, P3, P4, P5") String code) {
        return PriorityResponse.from(catalog.priority(code));
    }
}
