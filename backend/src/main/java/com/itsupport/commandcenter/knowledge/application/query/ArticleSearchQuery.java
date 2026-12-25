package com.itsupport.commandcenter.knowledge.application.query;

import com.itsupport.commandcenter.knowledge.domain.ArticleStatus;
import java.util.Arrays;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Filters of the article list; every filter is optional. {@code text} is a full-text search: every
 * word must match, {@code "quoted words"} match as a phrase, {@code or} separates alternatives and
 * a leading {@code -} excludes a word. {@code statuses} are {@code ArticleStatus} names; without
 * them archived articles are left out.
 */
public record ArticleSearchQuery(String text, Set<String> statuses, UUID categoryId, UUID tagId) {

    private static final Set<String> NOT_ARCHIVED = Arrays.stream(ArticleStatus.values())
            .filter(status -> status != ArticleStatus.ARCHIVED)
            .map(Enum::name)
            .collect(Collectors.toUnmodifiableSet());

    public ArticleSearchQuery {
        text = text == null || text.isBlank() ? null : text.strip();
        statuses = statuses == null || statuses.isEmpty() ? NOT_ARCHIVED : Set.copyOf(statuses);
    }

    public static ArticleSearchQuery text(String text) {
        return new ArticleSearchQuery(text, null, null, null);
    }
}
