package com.itsupport.commandcenter.search.infrastructure;

import com.itsupport.commandcenter.search.domain.SearchText;
import java.util.stream.Collectors;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

/** Search on Oracle (ADR-010): the Oracle Text indexes of V9 and V10, each covering every text field of its table. */
@Repository
@Profile("oracle")
class SearchOracleAdapter extends NativeSearch {

    /**
     * For {@code CONTAINS}. Inside braces Oracle Text takes operators, wildcards and reserved words
     * literally, and a term never holds a brace, so no input can end the escape.
     */
    @Override
    String fullTextQuery(SearchText text) {
        return text.alternatives().stream()
                .map(alternative -> "((" + alternative.wanted().stream().map(term -> "{" + term + "}")
                        .collect(Collectors.joining(" AND ")) + ")"
                        + alternative.excluded().stream().map(term -> " NOT {" + term + "}")
                                .collect(Collectors.joining()) + ")")
                .collect(Collectors.joining(" OR "));
    }

    @Override
    String matchCondition(String indexedColumn, String parameter) {
        return "CONTAINS(x." + indexedColumn + ", :" + parameter + ", 1) > 0";
    }

    @Override
    String rankExpression() {
        return "SCORE(1)";
    }

    @Override
    boolean ranksWhileMatching() {
        return true;
    }
}
