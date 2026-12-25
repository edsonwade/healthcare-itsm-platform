package com.itsupport.commandcenter.search.application;

import com.itsupport.commandcenter.search.application.SearchHitView.TicketSummary;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** An old, resolved ticket like the one asked about, for reference only (Doc §3.15). */
public record SimilarTicketView(TicketSummary ticket, String description, String errorMessage, Match match,
        PastResolution resolution, List<Article> articles) {

    /**
     * Why the ticket is in the list.
     *
     * @param sharedWords      words of the asked ticket found in this one, never empty
     * @param sharedCategoryId the subcategory both have, or else the category; null when neither
     */
    public record Match(List<String> sharedWords, UUID sharedCategoryId, List<UUID> sharedTagIds) {
    }

    /**
     * The resolution in force of the last cycle.
     *
     * @param rootCause       the resolution's, or else the one the latest investigation that has one found
     * @param calendarSeconds from the opening of the cycle to the resolution
     * @param businessSeconds time the SLA clock consumed; null without an SLA policy
     */
    public record PastResolution(String summary, String rootCause, String solution, Instant resolvedAt,
            long calendarSeconds, Long businessSeconds, String slaOutcome) {
    }

    /** A knowledge article created from the ticket or linked to it; archived ones are left out. */
    public record Article(UUID id, String title, String status) {
    }
}
