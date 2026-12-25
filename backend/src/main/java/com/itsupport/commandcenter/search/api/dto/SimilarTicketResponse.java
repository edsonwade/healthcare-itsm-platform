package com.itsupport.commandcenter.search.api.dto;

import com.itsupport.commandcenter.search.application.SearchHitView.TicketSummary;
import com.itsupport.commandcenter.search.application.SimilarTicketView;
import com.itsupport.commandcenter.search.application.SimilarTicketView.Match;
import com.itsupport.commandcenter.search.application.SimilarTicketView.PastResolution;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** A resolved ticket like the one asked about, for reference only. */
public record SimilarTicketResponse(
        UUID ticketId,
        String easyVistaReference,
        String subject,
        String status,
        String priorityCode,
        @Schema(nullable = true) String description,
        @Schema(nullable = true) String errorMessage,
        MatchResponse match,
        PastResolutionResponse resolution,
        @Schema(description = "Knowledge articles created from the ticket or linked to it, archived ones left out")
        List<ArticleResponse> articles) {

    /** Why the ticket is in the list. */
    @Schema(name = "SimilarTicketMatch")
    public record MatchResponse(
            @Schema(description = "Words of the subject and error message found in this ticket")
            List<String> sharedWords,
            @Schema(description = "The subcategory both have, or else the category", nullable = true)
            UUID sharedCategoryId,
            List<UUID> sharedTagIds) {
    }

    /** The resolution in force of the last cycle. */
    @Schema(name = "SimilarTicketResolution")
    public record PastResolutionResponse(
            String summary,
            @Schema(description = "Of the resolution, or else of the latest investigation with one", nullable = true)
            String rootCause,
            @Schema(nullable = true) String solution,
            Instant resolvedAt,
            long calendarSeconds,
            @Schema(description = "Time the SLA clock consumed", nullable = true) Long businessSeconds,
            @Schema(allowableValues = {"RESOLVED_WITHIN_SLA", "RESOLVED_OUTSIDE_SLA", "NOT_CONFIGURED"})
            String slaOutcome) {
    }

    @Schema(name = "SimilarTicketArticle")
    public record ArticleResponse(UUID id, String title, String status) {
    }

    public static SimilarTicketResponse from(SimilarTicketView view) {
        TicketSummary ticket = view.ticket();
        Match match = view.match();
        PastResolution resolution = view.resolution();
        return new SimilarTicketResponse(ticket.id(), ticket.easyVistaReference(), ticket.subject(), ticket.status(),
                ticket.priorityCode(), view.description(), view.errorMessage(),
                new MatchResponse(match.sharedWords(), match.sharedCategoryId(), match.sharedTagIds()),
                new PastResolutionResponse(resolution.summary(), resolution.rootCause(), resolution.solution(),
                        resolution.resolvedAt(), resolution.calendarSeconds(), resolution.businessSeconds(),
                        resolution.slaOutcome()),
                view.articles().stream()
                        .map(article -> new ArticleResponse(article.id(), article.title(), article.status())).toList());
    }
}
