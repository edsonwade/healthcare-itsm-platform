package com.itsupport.commandcenter.knowledge.infrastructure;

import java.util.Optional;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

/**
 * Article search on PostgreSQL (ADR-010): the generated {@code search_vector} column and its GIN
 * index {@code ix_ka_search}. PostgreSQL is the primary database and not every environment names a
 * vendor profile (docker, local, test), so this adapter is the one in use unless {@code oracle} is on.
 */
@Repository
@Profile("!oracle")
class ArticleSearchPostgresAdapter extends NativeArticleSearch {

    /** {@code websearch_to_tsquery} accepts any text, so what the user typed is bound as it is. */
    @Override
    Optional<String> fullTextQuery(String text) {
        return Optional.of(text);
    }

    @Override
    String matchCondition() {
        return "a.search_vector @@ websearch_to_tsquery('simple', :q)";
    }

    @Override
    String rankExpression() {
        return "ts_rank_cd(a.search_vector, websearch_to_tsquery('simple', :q))";
    }
}
