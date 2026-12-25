package com.itsupport.commandcenter.knowledge.infrastructure;

import java.util.Optional;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

/**
 * Article search on Oracle (ADR-010): the Oracle Text index {@code ix_ka_search}, declared on
 * {@code title} and covering every text column of the article.
 */
@Repository
@Profile("oracle")
class ArticleSearchOracleAdapter extends NativeArticleSearch {

    @Override
    Optional<String> fullTextQuery(String text) {
        return OracleTextQuery.from(text);
    }

    @Override
    String matchCondition() {
        return "CONTAINS(a.title, :q, 1) > 0";
    }

    @Override
    String rankExpression() {
        return "SCORE(1)";
    }
}
