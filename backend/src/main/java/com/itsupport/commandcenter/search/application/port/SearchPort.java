package com.itsupport.commandcenter.search.application.port;

import com.itsupport.commandcenter.search.application.SearchHitView.TicketSummary;
import com.itsupport.commandcenter.search.application.query.AdvancedSearchQuery;
import com.itsupport.commandcenter.search.application.query.SearchSource;
import com.itsupport.commandcenter.search.domain.SearchText;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/** Full-text search over tickets, investigations, resolutions and articles; one adapter per vendor (ADR-010). */
public interface SearchPort {

    /** Sort properties the search accepts. */
    Set<String> SORTABLE = Set.of("relevance", "occurredAt", "title");

    /**
     * One page of matches. All the words must be in the same record. Without a sort the most
     * relevant come first; equal matches are ordered newest first, so pages never overlap. An
     * adapter may rank only the newest matches of a very broad search; the others follow them,
     * newest first. A resolution replaced by a correction is left out.
     *
     * @throws IllegalArgumentException for a sort property outside {@link #SORTABLE}
     */
    Page<HitRow> search(SearchText text, AdvancedSearchQuery filters, Pageable pageable);

    /**
     * One match.
     *
     * @param ticket        the ticket it belongs to; null for an article
     * @param articleStatus null unless it is an article
     * @param texts         its text fields other than the title, most telling first; elements may be null
     */
    record HitRow(SearchSource source, UUID id, String title, Instant occurredAt, UUID categoryId,
            TicketSummary ticket, String articleStatus, List<String> texts) {
    }
}
