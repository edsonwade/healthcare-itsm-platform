package com.itsupport.commandcenter.knowledge.api;

import com.itsupport.commandcenter.knowledge.api.dto.ArticleDtos;
import com.itsupport.commandcenter.knowledge.api.dto.ArticleDtos.ArticleResponse;
import com.itsupport.commandcenter.knowledge.api.dto.ArticleDtos.ArticleSummaryResponse;
import com.itsupport.commandcenter.knowledge.api.dto.ArticleDtos.ArticleVersionRequest;
import com.itsupport.commandcenter.knowledge.api.dto.ArticleDtos.CreateArticleRequest;
import com.itsupport.commandcenter.knowledge.api.dto.ArticleDtos.UpdateArticleRequest;
import com.itsupport.commandcenter.knowledge.application.ArticleViews.ArticleView;
import com.itsupport.commandcenter.knowledge.application.KnowledgeCommandService;
import com.itsupport.commandcenter.knowledge.application.KnowledgeQueryService;
import com.itsupport.commandcenter.knowledge.application.command.ArticleCommands.CreateArticleFromTicketCommand;
import com.itsupport.commandcenter.knowledge.application.port.ArticleSearchPort;
import com.itsupport.commandcenter.knowledge.application.query.ArticleSearchQuery;
import com.itsupport.commandcenter.shared.web.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * Knowledge base (Doc §3.13): articles written on their own or from a resolved ticket, with
 * full-text search. Every signed-in role reads; OWNER and ANALYST write. Articles are archived,
 * never deleted: there is no DELETE (405).
 */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "Knowledge")
public class KnowledgeArticleController {

    private final KnowledgeQueryService queries;
    private final KnowledgeCommandService commands;

    public KnowledgeArticleController(KnowledgeQueryService queries, KnowledgeCommandService commands) {
        this.queries = queries;
        this.commands = commands;
    }

    @GetMapping("/knowledge-articles")
    @Operation(summary = "List and search articles", description = "Paginated (page, size up to 200, sort by title, "
            + "createdAt, updatedAt or publishedAt). q is a full-text search over all the text of an article: every "
            + "word must match, \"quoted words\" are a phrase, or separates alternatives, -word excludes. Without a "
            + "sort, a search comes most relevant first and a plain list most recently updated first. Archived "
            + "articles are hidden unless status=ARCHIVED.")
    @ApiResponse(responseCode = "200", description = "One page of articles")
    @ApiResponse(responseCode = "400", description = "Invalid filter or sort")
    public PageResponse<ArticleSummaryResponse> list(
            @RequestParam(required = false) @Size(max = 200) String q,
            @Parameter(description = "Statuses to include (repeatable)")
            @RequestParam(required = false) List<@Pattern(regexp = ArticleDtos.STATUSES) String> status,
            @RequestParam(required = false) UUID categoryId,
            @RequestParam(required = false) UUID tagId,
            @PageableDefault(size = 20) Pageable pageable) {
        for (Sort.Order order : pageable.getSort()) {
            if (!ArticleSearchPort.SORTABLE.contains(order.getProperty())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Articles cannot be sorted by '" + order.getProperty() + "'.");
            }
        }
        ArticleSearchQuery query = new ArticleSearchQuery(q, status == null ? null : Set.copyOf(status), categoryId,
                tagId);
        return PageResponse.from(queries.search(query, pageable), ArticleSummaryResponse::from);
    }

    @PostMapping("/knowledge-articles")
    @Operation(summary = "Create an article", description = "It starts as a draft, independent of any ticket.")
    @ApiResponse(responseCode = "201", description = "Created; Location points to it")
    @ApiResponse(responseCode = "400", description = "Invalid fields")
    @ApiResponse(responseCode = "403", description = "Read-only role")
    @ApiResponse(responseCode = "422", description = "Unknown category, tag or related ticket")
    public ResponseEntity<ArticleResponse> create(@Valid @RequestBody CreateArticleRequest request) {
        return created(commands.create(request.toCommand()));
    }

    @PostMapping("/tickets/{ticketId}/knowledge-articles")
    @Operation(summary = "Create an article from a resolved ticket", description = "A draft filled in with the "
            + "resolution in force (root cause, solution), completed by the latest investigation, and with the "
            + "ticket's category and tags.")
    @ApiResponse(responseCode = "201", description = "Created; Location points to it")
    @ApiResponse(responseCode = "403", description = "Read-only role")
    @ApiResponse(responseCode = "404", description = "No such ticket")
    @ApiResponse(responseCode = "409", description = "The ticket is not resolved")
    public ResponseEntity<ArticleResponse> createFromTicket(@PathVariable UUID ticketId) {
        return created(commands.createFromTicket(new CreateArticleFromTicketCommand(ticketId)));
    }

    @GetMapping("/knowledge-articles/{id}")
    @Operation(summary = "One article with its tags and related tickets")
    @ApiResponse(responseCode = "200", description = "The article")
    @ApiResponse(responseCode = "404", description = "No such article")
    public ArticleResponse article(@PathVariable UUID id) {
        return ArticleResponse.from(queries.article(id));
    }

    @PutMapping("/knowledge-articles/{id}")
    @Operation(summary = "Replace the content of an article", description = "Needs the version last read. The status "
            + "changes through publish, archive and unarchive only.")
    @ApiResponse(responseCode = "200", description = "Updated")
    @ApiResponse(responseCode = "400", description = "Invalid fields")
    @ApiResponse(responseCode = "403", description = "Read-only role")
    @ApiResponse(responseCode = "404", description = "No such article")
    @ApiResponse(responseCode = "409", description = "Changed since it was read, or archived")
    @ApiResponse(responseCode = "422", description = "Unknown category, tag or related ticket")
    public ArticleResponse update(@PathVariable UUID id, @Valid @RequestBody UpdateArticleRequest request) {
        return ArticleResponse.from(commands.update(request.toCommand(id)));
    }

    @PostMapping("/knowledge-articles/{id}/publish")
    @Operation(summary = "Publish a draft")
    @ApiResponse(responseCode = "200", description = "Published")
    @ApiResponse(responseCode = "403", description = "Read-only role")
    @ApiResponse(responseCode = "404", description = "No such article")
    @ApiResponse(responseCode = "409", description = "Not a draft, or changed since read")
    public ArticleResponse publish(@PathVariable UUID id, @Valid @RequestBody ArticleVersionRequest request) {
        return ArticleResponse.from(commands.publish(request.toCommand(id)));
    }

    @PostMapping("/knowledge-articles/{id}/archive")
    @Operation(summary = "Archive an article (instead of deleting it)")
    @ApiResponse(responseCode = "200", description = "Archived")
    @ApiResponse(responseCode = "403", description = "Read-only role")
    @ApiResponse(responseCode = "404", description = "No such article")
    @ApiResponse(responseCode = "409", description = "Already archived, or changed since read")
    public ArticleResponse archive(@PathVariable UUID id, @Valid @RequestBody ArticleVersionRequest request) {
        return ArticleResponse.from(commands.archive(request.toCommand(id)));
    }

    @PostMapping("/knowledge-articles/{id}/unarchive")
    @Operation(summary = "Restore an archived article to the status it had before")
    @ApiResponse(responseCode = "200", description = "Restored")
    @ApiResponse(responseCode = "403", description = "Read-only role")
    @ApiResponse(responseCode = "404", description = "No such article")
    @ApiResponse(responseCode = "409", description = "Not archived, or changed since read")
    public ArticleResponse unarchive(@PathVariable UUID id, @Valid @RequestBody ArticleVersionRequest request) {
        return ArticleResponse.from(commands.unarchive(request.toCommand(id)));
    }

    private static ResponseEntity<ArticleResponse> created(ArticleView article) {
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath().path("/api/v1/knowledge-articles/{id}")
                .buildAndExpand(article.id()).toUri();
        return ResponseEntity.created(location).body(ArticleResponse.from(article));
    }
}
