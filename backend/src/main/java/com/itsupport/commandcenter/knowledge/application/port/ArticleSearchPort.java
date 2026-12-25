package com.itsupport.commandcenter.knowledge.application.port;

import com.itsupport.commandcenter.knowledge.application.query.ArticleSearchQuery;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/** Article list and full-text search; one adapter per database vendor (ADR-010). */
public interface ArticleSearchPort {

    /** Sort properties the search accepts. */
    Set<String> SORTABLE = Set.of("title", "createdAt", "updatedAt", "publishedAt");

    /**
     * One page of matching articles. Without a sort, a text search comes most relevant first and a
     * plain list most recently updated first.
     *
     * @throws IllegalArgumentException for a sort property outside {@link #SORTABLE}
     */
    Page<ArticleRow> search(ArticleSearchQuery query, Pageable pageable);

    /** One article of the list, without its long text. */
    record ArticleRow(UUID id, String title, String summary, UUID categoryId, UUID sourceTicketId, String status,
            Instant publishedAt, Instant createdAt, Instant updatedAt, String updatedBy, long version) {
    }
}
