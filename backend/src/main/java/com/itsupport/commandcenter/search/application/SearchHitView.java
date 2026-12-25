package com.itsupport.commandcenter.search.application;

import com.itsupport.commandcenter.search.application.query.SearchSource;
import java.time.Instant;
import java.util.UUID;

/**
 * One match of the advanced search.
 *
 * @param title         ticket subject, investigation title or article title; a resolution has its ticket's subject
 * @param excerpt       plain text around the first searched term; null when the record has no text besides the title
 * @param occurredAt    ticket received, investigation or article created, ticket resolved
 * @param categoryId    category of the ticket or of the article; may be null
 * @param ticket        the ticket the match belongs to; null for an article
 * @param articleStatus null unless it is an article
 */
public record SearchHitView(SearchSource source, UUID id, String title, String excerpt, Instant occurredAt,
        UUID categoryId, TicketSummary ticket, String articleStatus) {

    public record TicketSummary(UUID id, String easyVistaReference, String subject, String status,
            String priorityCode) {
    }
}
