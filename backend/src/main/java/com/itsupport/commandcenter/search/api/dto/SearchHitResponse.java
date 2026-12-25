package com.itsupport.commandcenter.search.api.dto;

import com.itsupport.commandcenter.search.application.SearchHitView;
import com.itsupport.commandcenter.search.application.SearchHitView.TicketSummary;
import com.itsupport.commandcenter.search.application.query.SearchSource;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

/** One match of the search; {@code ticket} is null for an article, {@code articleStatus} for anything else. */
public record SearchHitResponse(
        SearchSource source,
        @Schema(description = "Id of the ticket, investigation, resolution or article") UUID id,
        @Schema(description = "A resolution has its ticket's subject") String title,
        @Schema(description = "Plain text around the first searched term", nullable = true) String excerpt,
        @Schema(description = "Ticket received, investigation or article created, ticket resolved") Instant occurredAt,
        @Schema(nullable = true) UUID categoryId,
        @Schema(nullable = true) TicketResponse ticket,
        @Schema(nullable = true) String articleStatus) {

    /** The ticket a match belongs to. */
    @Schema(name = "SearchHitTicket")
    public record TicketResponse(UUID id, String easyVistaReference, String subject, String status,
            String priorityCode) {
    }

    public static SearchHitResponse from(SearchHitView hit) {
        TicketSummary ticket = hit.ticket();
        return new SearchHitResponse(hit.source(), hit.id(), hit.title(), hit.excerpt(), hit.occurredAt(),
                hit.categoryId(), ticket == null ? null : new TicketResponse(ticket.id(), ticket.easyVistaReference(),
                        ticket.subject(), ticket.status(), ticket.priorityCode()), hit.articleStatus());
    }
}
