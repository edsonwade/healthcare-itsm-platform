package com.itsupport.commandcenter.search.api;

import com.itsupport.commandcenter.search.api.dto.AnalysisChecklistResponse;
import com.itsupport.commandcenter.search.api.dto.SimilarTicketResponse;
import com.itsupport.commandcenter.search.application.AnalysisChecklistService;
import com.itsupport.commandcenter.search.application.SimilarTicketsQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Similar historical tickets and analysis checklist (Doc §3.15, TASK-055). Every signed-in role reads. */
@RestController
@Tag(name = "Search")
public class SimilarTicketsController {

    private final SimilarTicketsQueryService queries;
    private final AnalysisChecklistService checklist;

    public SimilarTicketsController(SimilarTicketsQueryService queries, AnalysisChecklistService checklist) {
        this.queries = queries;
        this.checklist = checklist;
    }

    @GetMapping("/api/v1/tickets/{id}/similar")
    @Operation(summary = "Similar resolved tickets", description = "Resolved tickets, archived ones included, that "
            + "share words of the subject or error message; rare words count more, and the same category and tags "
            + "raise a case. Best first, each with the reason it matches. For reference only: nothing is changed.")
    @ApiResponse(responseCode = "200", description = "The similar tickets, possibly none")
    @ApiResponse(responseCode = "400", description = "Invalid id or limit")
    @ApiResponse(responseCode = "404", description = "The ticket does not exist")
    public List<SimilarTicketResponse> similar(@PathVariable UUID id,
            @RequestParam(defaultValue = "5") @Min(1) @Max(10) int limit) {
        return queries.similarTo(id, limit).stream().map(SimilarTicketResponse::from).toList();
    }

    @GetMapping("/api/v1/tickets/{id}/analysis-checklist")
    @Operation(summary = "Problem summary and analysis checklist",
            description = "A short summary of the reported problem and a list of things to check, built from the "
                    + "ticket's own data and from similar resolved tickets and knowledge articles. Each item shows "
                    + "where it comes from. Informational only: nothing is changed and no outside service is called.")
    @ApiResponse(responseCode = "200", description = "The checklist, possibly with no similar tickets")
    @ApiResponse(responseCode = "400", description = "Invalid id")
    @ApiResponse(responseCode = "404", description = "The ticket does not exist")
    public AnalysisChecklistResponse analysisChecklist(@PathVariable UUID id) {
        return AnalysisChecklistResponse.from(checklist.checklist(id));
    }
}
