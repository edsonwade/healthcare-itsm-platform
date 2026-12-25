package com.itsupport.commandcenter.search.api;

import com.itsupport.commandcenter.search.api.dto.SearchHitResponse;
import com.itsupport.commandcenter.search.application.SearchQueryService;
import com.itsupport.commandcenter.search.application.port.SearchPort;
import com.itsupport.commandcenter.search.application.query.AdvancedSearchQuery;
import com.itsupport.commandcenter.search.application.query.SearchSource;
import com.itsupport.commandcenter.shared.web.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Advanced search (Doc §3.14) over tickets, investigations, resolutions and articles. Every signed-in role reads. */
@RestController
@RequestMapping("/api/v1/search")
@Tag(name = "Search")
public class SearchController {

    /** The lifecycle states (APPLICATION_ARCHITECTURE.md §3). */
    private static final String TICKET_STATUSES = "NEW|TO_DO|IN_PROGRESS|WAITING|RESOLVED|REOPENED|ARCHIVED";

    private final SearchQueryService queries;

    public SearchController(SearchQueryService queries) {
        this.queries = queries;
    }

    @GetMapping
    @Operation(summary = "Search everything", description = "Full-text search over tickets (reference, subject, "
            + "description, error message), investigations, resolutions and knowledge articles. Every word must be "
            + "in the same record, \"quoted words\" are a phrase, or separates alternatives, -word excludes. "
            + "Paginated (page, size up to 200, sort by relevance, occurredAt or title; default relevance,desc). "
            + "On PostgreSQL only the newest 1,000 matches are ranked, the others follow newest first. "
            + "Archived tickets and articles are hidden unless includeArchived=true or status=ARCHIVED. A "
            + "resolution replaced by a correction is not returned.")
    @ApiResponse(responseCode = "200", description = "One page of matches")
    @ApiResponse(responseCode = "400", description = "Missing text, or an invalid filter or sort")
    public PageResponse<SearchHitResponse> search(
            @RequestParam @NotBlank @Size(max = 200) String q,
            @Parameter(description = "Where to search (repeatable); none searches everywhere")
            @RequestParam(required = false) Set<SearchSource> source,
            @Parameter(description = "Ticket statuses (repeatable); leaves articles out")
            @RequestParam(required = false)
            List<@Pattern(regexp = TICKET_STATUSES, message = "must be a ticket status") String> status,
            @Parameter(description = "Priority codes (repeatable); leaves articles out")
            @RequestParam(required = false)
            List<@Pattern(regexp = "P[1-5]", message = "must be one of P1, P2, P3, P4, P5") String> priority,
            @Parameter(description = "Category or subcategory of the ticket, or category of the article")
            @RequestParam(required = false) UUID categoryId,
            @RequestParam(required = false) UUID tagId,
            @Parameter(description = "First instant of occurredAt included (ISO 8601, UTC)")
            @RequestParam(required = false) Instant from,
            @Parameter(description = "First instant of occurredAt left out (ISO 8601, UTC)")
            @RequestParam(required = false) Instant to,
            @RequestParam(defaultValue = "false") boolean includeArchived,
            @PageableDefault(size = 20) Pageable pageable) {
        for (Sort.Order order : pageable.getSort()) {
            if (!SearchPort.SORTABLE.contains(order.getProperty())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Matches cannot be sorted by '" + order.getProperty() + "'.");
            }
        }
        AdvancedSearchQuery query = new AdvancedSearchQuery(q, source, status == null ? null : Set.copyOf(status),
                priority == null ? null : Set.copyOf(priority), categoryId, tagId, from, to, includeArchived);
        return PageResponse.from(queries.search(query, pageable), SearchHitResponse::from);
    }
}
