package com.itsupport.commandcenter.knowledge.infrastructure;

import com.itsupport.commandcenter.knowledge.application.port.ArticleSearchPort;
import com.itsupport.commandcenter.knowledge.application.query.ArticleSearchQuery;
import com.itsupport.commandcenter.shared.error.InvalidArgumentException;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Tuple;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.hibernate.query.NativeQuery;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/**
 * The part of the article search both vendors share: filters, order, paging and row mapping. The
 * vendor adapter adds only the full-text condition and rank. Every SQL fragment is a constant of
 * this package; values are bound parameters.
 */
abstract class NativeArticleSearch implements ArticleSearchPort {

    private static final String COLUMNS = """
            SELECT a.id, a.title, a.summary, a.category_id, a.source_ticket_id, a.article_status, a.published_at,
                   a.created_at, a.updated_at, a.updated_by, a.version
            """;

    private static final Map<String, String> SORT_COLUMNS = Map.of(
            "title", "a.title",
            "createdAt", "a.created_at",
            "updatedAt", "a.updated_at",
            "publishedAt", "a.published_at");

    @PersistenceContext
    private EntityManager entityManager;

    /**
     * The value to bind as {@code :q} for what the user typed; empty when it holds nothing to search
     * for, and then nothing matches.
     */
    abstract Optional<String> fullTextQuery(String text);

    /** SQL condition on alias {@code a} that is true when the article matches {@code :q}. */
    abstract String matchCondition();

    /** SQL expression, higher for a better match; may use {@code :q}. */
    abstract String rankExpression();

    @Override
    public Page<ArticleRow> search(ArticleSearchQuery query, Pageable pageable) {
        Optional<String> fullText = Optional.ofNullable(query.text()).flatMap(this::fullTextQuery);
        if (query.text() != null && fullText.isEmpty()) {
            return Page.empty(pageable);
        }
        String matching = matching(query, fullText.isPresent());
        String order = orderBy(pageable.getSort(), fullText.isPresent());
        Long total = bind(tuples("SELECT COUNT(*) AS total" + matching), query, fullText)
                .addScalar("total", Long.class)
                .getSingleResult()
                .get("total", Long.class);
        if (total == 0 || pageable.getOffset() >= total) {
            return new PageImpl<>(List.of(), pageable, total);
        }
        List<Tuple> rows = bind(tuples(COLUMNS + matching + order), query, fullText)
                .addScalar("id", UUID.class)
                .addScalar("title", String.class)
                .addScalar("summary", String.class)
                .addScalar("category_id", UUID.class)
                .addScalar("source_ticket_id", UUID.class)
                .addScalar("article_status", String.class)
                .addScalar("published_at", Instant.class)
                .addScalar("created_at", Instant.class)
                .addScalar("updated_at", Instant.class)
                .addScalar("updated_by", String.class)
                .addScalar("version", Long.class)
                .setFirstResult(Math.toIntExact(pageable.getOffset()))
                .setMaxResults(pageable.getPageSize())
                .getResultList();
        return new PageImpl<>(rows.stream().map(NativeArticleSearch::row).toList(), pageable, total);
    }

    private String matching(ArticleSearchQuery query, boolean fullText) {
        StringBuilder sql = new StringBuilder(" FROM knowledge_articles a WHERE a.article_status IN (:statuses)");
        if (query.categoryId() != null) {
            sql.append(" AND a.category_id = :categoryId");
        }
        if (query.tagId() != null) {
            sql.append(" AND EXISTS (SELECT 1 FROM knowledge_article_tags t"
                    + " WHERE t.article_id = a.id AND t.tag_id = :tagId)");
        }
        if (fullText) {
            sql.append(" AND ").append(matchCondition());
        }
        return sql.toString();
    }

    /** The id closes every order, so pages never overlap. */
    private String orderBy(Sort sort, boolean fullText) {
        String order;
        if (sort.isSorted()) {
            order = sort.stream().map(NativeArticleSearch::orderColumn).collect(Collectors.joining(", "));
        } else {
            order = (fullText ? rankExpression() + " DESC, " : "") + "a.updated_at DESC";
        }
        return " ORDER BY " + order + ", a.id DESC";
    }

    private static String orderColumn(Sort.Order order) {
        String column = SORT_COLUMNS.get(order.getProperty());
        if (column == null) {
            throw new InvalidArgumentException("knowledge.sort.unsupported", order.getProperty());
        }
        return column + (order.isAscending() ? " ASC" : " DESC");
    }

    @SuppressWarnings("unchecked")
    private NativeQuery<Tuple> tuples(String sql) {
        return entityManager.createNativeQuery(sql, Tuple.class).unwrap(NativeQuery.class);
    }

    private static NativeQuery<Tuple> bind(NativeQuery<Tuple> sql, ArticleSearchQuery query,
            Optional<String> fullText) {
        sql.setParameterList("statuses", query.statuses(), String.class);
        if (query.categoryId() != null) {
            sql.setParameter("categoryId", query.categoryId(), UUID.class);
        }
        if (query.tagId() != null) {
            sql.setParameter("tagId", query.tagId(), UUID.class);
        }
        fullText.ifPresent(value -> sql.setParameter("q", value, String.class));
        return sql;
    }

    private static ArticleRow row(Tuple row) {
        return new ArticleRow(row.get("id", UUID.class), row.get("title", String.class),
                row.get("summary", String.class), row.get("category_id", UUID.class),
                row.get("source_ticket_id", UUID.class), row.get("article_status", String.class),
                row.get("published_at", Instant.class), row.get("created_at", Instant.class),
                row.get("updated_at", Instant.class), row.get("updated_by", String.class),
                row.get("version", Long.class));
    }
}
