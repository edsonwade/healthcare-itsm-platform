package com.itsupport.commandcenter.search.infrastructure;

import com.itsupport.commandcenter.search.domain.SearchText;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

/**
 * Search on PostgreSQL (ADR-010): the generated {@code search_vector} columns, their GIN indexes and
 * field weights. PostgreSQL is the primary database and not every environment names a vendor
 * profile, so this adapter is the one in use unless {@code oracle} is on.
 */
@Repository
@Profile("!oracle")
class SearchPostgresAdapter extends NativeSearch {

    /**
     * A subquery, so it is evaluated once: a prepared statement run several times gets a generic plan,
     * which would otherwise parse the text again for every row it looks at.
     */
    private static String query(String parameter) {
        return "(SELECT websearch_to_tsquery('simple', :" + parameter + "))";
    }

    /** For {@code websearch_to_tsquery}; every term is quoted, so none is taken for an operator. */
    @Override
    String fullTextQuery(SearchText text) {
        return text.alternatives().stream()
                .map(alternative -> Stream.concat(
                                alternative.wanted().stream().map(term -> "\"" + term + "\""),
                                alternative.excluded().stream().map(term -> "-\"" + term + "\""))
                        .collect(Collectors.joining(" ")))
                .collect(Collectors.joining(" or "));
    }

    @Override
    String matchCondition(String indexedColumn, String parameter) {
        return "x.search_vector @@ " + query(parameter);
    }

    @Override
    String rankExpression() {
        return "ts_rank_cd(x.search_vector, " + query("q") + ")";
    }

    @Override
    boolean ranksWhileMatching() {
        return false;
    }
}
