package com.itsupport.commandcenter.search.application;

import com.itsupport.commandcenter.search.application.port.SearchPort;
import com.itsupport.commandcenter.search.application.port.SearchPort.HitRow;
import com.itsupport.commandcenter.search.application.query.AdvancedSearchQuery;
import com.itsupport.commandcenter.search.domain.SearchExcerpt;
import com.itsupport.commandcenter.search.domain.SearchText;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Advanced search (Doc §3.14). Read-only; every signed-in role searches. */
@Service
@Transactional(readOnly = true)
public class SearchQueryService {

    private final SearchPort search;

    public SearchQueryService(SearchPort search) {
        this.search = search;
    }

    /** One page of matches, see {@link SearchPort#search}; text with nothing to search for matches nothing. */
    public Page<SearchHitView> search(AdvancedSearchQuery query, Pageable pageable) {
        Optional<SearchText> text = SearchText.parse(query.text());
        if (text.isEmpty() || query.sources().isEmpty()) {
            return Page.empty(pageable);
        }
        List<String> terms = text.get().wantedTerms();
        return search.search(text.get(), query, pageable).map(row -> view(row, terms));
    }

    private static SearchHitView view(HitRow row, List<String> terms) {
        return new SearchHitView(row.source(), row.id(), row.title(), SearchExcerpt.of(row.texts(), terms),
                row.occurredAt(), row.categoryId(), row.ticket(), row.articleStatus());
    }
}
