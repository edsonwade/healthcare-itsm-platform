package com.itsupport.commandcenter.search.infrastructure;

import com.itsupport.commandcenter.search.application.SearchHitView.TicketSummary;
import com.itsupport.commandcenter.search.application.port.SearchPort;
import com.itsupport.commandcenter.search.application.query.AdvancedSearchQuery;
import com.itsupport.commandcenter.search.application.query.SearchSource;
import com.itsupport.commandcenter.search.domain.SearchText;
import com.itsupport.commandcenter.shared.error.InvalidArgumentException;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Tuple;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import org.hibernate.query.NativeQuery;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/**
 * The part of the search both vendors share. A first query matches every source, ranks and pages on
 * a few narrow columns; the long text is then read for the rows of the page only. The vendor adapter
 * adds the full-text condition and rank. Every SQL fragment is a constant of this package; values
 * are bound parameters.
 */
abstract class NativeSearch implements SearchPort {

    /**
     * Matches that get a rank where ranking is costly (PostgreSQL: 45 µs each and more, which made a
     * word found in 143,000 records take 4 s). Only a search too broad to read through goes past it.
     */
    private static final int RANKED = 1000;

    /**
     * How one source is read. In SQL {@code x} is its table.
     *
     * @param ticket        alias of the ticket a row belongs to: {@code x} for a ticket itself, {@code t}
     *                      for the table joined on {@code x.ticket_id}; null when there is no ticket
     * @param indexedColumn column Oracle Text declares the index on (V9, V10); the index covers every text field
     * @param condition     extra condition, or empty
     * @param texts         text columns for the excerpt, most telling first
     */
    private record Source(String table, String ticket, String title, String occurredAt, String indexedColumn,
            String condition, List<String> texts) {

        String from() {
            return " FROM " + table + " x" + ("t".equals(ticket) ? " JOIN tickets t ON t.id = x.ticket_id" : "");
        }
    }

    private static final Map<SearchSource, Source> SOURCES = Map.of(
            SearchSource.TICKET, new Source("tickets", "x", "x.subject", "x.received_at", "subject", "",
                    List.of("x.description", "x.error_message")),
            SearchSource.INVESTIGATION, new Source("ticket_investigations", "t", "x.title", "x.created_at",
                    "title", "", List.of("x.root_cause", "x.findings", "x.symptoms", "x.notes", "x.actions_taken")),
            SearchSource.RESOLUTION, new Source("ticket_resolutions", "t", "t.subject", "x.resolved_at",
                    "summary",
                    " AND NOT EXISTS (SELECT 1 FROM ticket_resolutions newer WHERE newer.supersedes_id = x.id)",
                    List.of("x.summary", "x.solution", "x.root_cause")),
            SearchSource.ARTICLE, new Source("knowledge_articles", null, "x.title", "x.created_at", "title", "",
                    List.of("x.summary", "x.problem", "x.symptoms", "x.root_cause", "x.solution",
                            "x.technical_environment", "x.troubleshooting_steps", "x.workaround")));

    private static final Map<String, String> SORT_COLUMNS = Map.of(
            "relevance", "h.relevance",
            "occurredAt", "h.occurred_at",
            "title", "h.title");

    @PersistenceContext
    private EntityManager entityManager;

    /** The value to bind as {@code :q}. */
    abstract String fullTextQuery(SearchText text);

    /** SQL condition that is true when the row of table alias {@code x} matches the named parameter. */
    abstract String matchCondition(String indexedColumn, String parameter);

    /** SQL expression for the same row, more than 0 and higher for a better match; may use {@code :q}. */
    abstract String rankExpression();

    /**
     * True when the engine knows the rank from matching. False when each rank costs a computation:
     * then only the {@link #RANKED} newest matches get one.
     */
    abstract boolean ranksWhileMatching();

    @Override
    public Page<HitRow> search(SearchText text, AdvancedSearchQuery filters, Pageable pageable) {
        Sort sort = pageable.getSort().isSorted() ? pageable.getSort() : Sort.by(Sort.Direction.DESC, "relevance");
        String order = orderBy(sort);
        Map<String, Consumer<NativeQuery<Tuple>>> parameters = new LinkedHashMap<>();
        parameters.put("q", sql -> sql.setParameter("q", fullTextQuery(text), String.class));
        String matches = filters.sources().stream().sorted()
                .map(source -> matches(source, filters, sort, parameters))
                .collect(Collectors.joining(" UNION ALL "));
        if (pageable.getOffset() > Integer.MAX_VALUE) {
            return new PageImpl<>(List.of(), pageable, count(matches, parameters));
        }
        boolean rankAfterwards = sort.getOrderFor("relevance") != null && !ranksWhileMatching();
        String counted = rankAfterwards ? rankNewest(matches, filters)
                : "SELECT m.*, COUNT(*) OVER () AS total FROM (" + matches + ") m";
        List<Tuple> hits = query("SELECT h.hit_source, h.id, h.total FROM (" + counted + ") h" + order, parameters)
                .addScalar("hit_source", String.class)
                .addScalar("id", UUID.class)
                .addScalar("total", Long.class)
                .setFirstResult(Math.toIntExact(pageable.getOffset()))
                .setMaxResults(pageable.getPageSize())
                .getResultList();
        if (hits.isEmpty()) {
            // Past the last page the window function has no row to carry the total.
            return new PageImpl<>(List.of(), pageable, pageable.getOffset() == 0 ? 0 : count(matches, parameters));
        }
        return new PageImpl<>(rows(hits), pageable, hits.getFirst().get("total", Long.class));
    }

    /**
     * Every match, with a rank for the newest ones and 0 for the rest. The rank is read by id, after
     * the matches are numbered, so sorting them never carries the search vectors along.
     */
    private String rankNewest(String matches, AdvancedSearchQuery filters) {
        String rank = filters.sources().stream().sorted()
                .map(source -> " WHEN n.hit_source = '" + source + "' THEN (SELECT " + rankExpression() + " FROM "
                        + SOURCES.get(source).table() + " x WHERE x.id = n.id)")
                .collect(Collectors.joining());
        return "SELECT n.*, CASE WHEN n.newest > " + RANKED + " THEN 0" + rank + " END AS relevance"
                + " FROM (SELECT m.*, COUNT(*) OVER () AS total,"
                + " ROW_NUMBER() OVER (ORDER BY m.occurred_at DESC, m.id DESC) AS newest FROM (" + matches + ") m) n";
    }

    private String matches(SearchSource name, AdvancedSearchQuery filters, Sort sort,
            Map<String, Consumer<NativeQuery<Tuple>>> parameters) {
        Source source = SOURCES.get(name);
        StringBuilder sql = new StringBuilder("SELECT '" + name + "' AS hit_source, x.id AS id, "
                + source.occurredAt() + " AS occurred_at"
                + (sort.getOrderFor("title") != null ? ", " + source.title() + " AS title" : "")
                + (sort.getOrderFor("relevance") != null && ranksWhileMatching()
                        ? ", " + rankExpression() + " AS relevance" : "")
                + source.from() + " WHERE " + matchCondition(source.indexedColumn(), "q") +source.condition());
        if (source.ticket() == null) {
            articleFilters(sql, filters);
        } else {
            ticketFilters(sql, source.ticket(), filters, parameters);
        }
        if (filters.categoryId() != null) {
            parameters.put("categoryId", query -> query.setParameter("categoryId", filters.categoryId(), UUID.class));
        }
        if (filters.tagId() != null) {
            parameters.put("tagId", query -> query.setParameter("tagId", filters.tagId(), UUID.class));
        }
        if (filters.from() != null) {
            sql.append(" AND ").append(source.occurredAt()).append(" >= :from");
            parameters.put("from", query -> query.setParameter("from", filters.from(), Instant.class));
        }
        if (filters.to() != null) {
            sql.append(" AND ").append(source.occurredAt()).append(" < :to");
            parameters.put("to", query -> query.setParameter("to", filters.to(), Instant.class));
        }
        return sql.toString();
    }

    private static void articleFilters(StringBuilder sql, AdvancedSearchQuery filters) {
        if (!filters.includeArchived()) {
            sql.append(" AND x.article_status <> 'ARCHIVED'");
        }
        if (filters.categoryId() != null) {
            sql.append(" AND x.category_id = :categoryId");
        }
        if (filters.tagId() != null) {
            sql.append(" AND EXISTS (SELECT 1 FROM knowledge_article_tags g"
                    + " WHERE g.article_id = x.id AND g.tag_id = :tagId)");
        }
    }

    /** @param ticket alias of the ticket, see {@link Source} */
    private static void ticketFilters(StringBuilder sql, String ticket, AdvancedSearchQuery filters,
            Map<String, Consumer<NativeQuery<Tuple>>> parameters) {
        String and = " AND " + ticket;
        if (!filters.ticketStatuses().isEmpty()) {
            sql.append(and).append(".status IN (:statuses)");
            parameters.put("statuses",
                    query -> query.setParameterList("statuses", filters.ticketStatuses(), String.class));
        } else if (!filters.includeArchived()) {
            sql.append(and).append(".status <> 'ARCHIVED'");
        }
        if (!filters.priorityCodes().isEmpty()) {
            sql.append(and).append(".priority_code IN (:priorities)");
            parameters.put("priorities",
                    query -> query.setParameterList("priorities", filters.priorityCodes(), String.class));
        }
        if (filters.categoryId() != null) {
            sql.append(" AND :categoryId IN (").append(ticket).append(".category_id, ").append(ticket)
                    .append(".subcategory_id)");
        }
        if (filters.tagId() != null) {
            sql.append(" AND EXISTS (SELECT 1 FROM ticket_tags g WHERE g.tag_id = :tagId AND g.ticket_id = ")
                    .append(ticket).append(".id)");
        }
    }

    /** Newest first and then the id close every order, so pages never overlap. */
    private static String orderBy(Sort sort) {
        return " ORDER BY " + sort.stream().map(NativeSearch::orderColumn).collect(Collectors.joining(", "))
                + (sort.getOrderFor("occurredAt") == null ? ", h.occurred_at DESC" : "") + ", h.id DESC";
    }

    private static String orderColumn(Sort.Order order) {
        String column = SORT_COLUMNS.get(order.getProperty());
        if (column == null) {
            throw new InvalidArgumentException("search.sort.unsupported", order.getProperty());
        }
        return column + (order.isAscending() ? " ASC" : " DESC");
    }

    private long count(String matches, Map<String, Consumer<NativeQuery<Tuple>>> parameters) {
        return query("SELECT COUNT(*) AS total FROM (" + matches + ") h", parameters)
                .addScalar("total", Long.class)
                .getSingleResult()
                .get("total", Long.class);
    }

    /** The rows of the page with their text, in the order of {@code hits}. */
    private List<HitRow> rows(List<Tuple> hits) {
        Map<SearchSource, List<UUID>> ids = hits.stream().collect(Collectors.groupingBy(
                hit -> SearchSource.valueOf(hit.get("hit_source", String.class)),
                Collectors.mapping(hit -> hit.get("id", UUID.class), Collectors.toList())));
        Map<UUID, HitRow> rows = new HashMap<>();
        ids.forEach((source, page) -> load(source, page).forEach(row -> rows.put(row.id(), row)));
        return hits.stream().map(hit -> rows.get(hit.get("id", UUID.class))).filter(Objects::nonNull).toList();
    }

    private List<HitRow> load(SearchSource name, List<UUID> ids) {
        Source source = SOURCES.get(name);
        String t = source.ticket();
        boolean ofTicket = t != null;
        StringBuilder columns = new StringBuilder("SELECT x.id AS id, " + source.title() + " AS title, "
                + source.occurredAt() + " AS occurred_at, " + (ofTicket
                        ? t + ".category_id AS category_id, " + t + ".id AS ticket_id, " + t
                                + ".easyvista_reference AS reference, " + t + ".subject AS subject, " + t
                                + ".status AS status, " + t + ".priority_code AS priority_code"
                        : "x.category_id AS category_id, x.article_status AS status"));
        for (int i = 0; i < source.texts().size(); i++) {
            columns.append(", ").append(source.texts().get(i)).append(" AS text_").append(i);
        }
        NativeQuery<Tuple> query = query(columns + source.from() + " WHERE x.id IN (:ids)",
                Map.of("ids", sql -> sql.setParameterList("ids", ids, UUID.class)))
                .addScalar("id", UUID.class)
                .addScalar("title", String.class)
                .addScalar("occurred_at", Instant.class)
                .addScalar("category_id", UUID.class)
                .addScalar("status", String.class);
        if (ofTicket) {
            query.addScalar("ticket_id", UUID.class)
                    .addScalar("reference", String.class)
                    .addScalar("subject", String.class)
                    .addScalar("priority_code", String.class);
        }
        for (int i = 0; i < source.texts().size(); i++) {
            query.addScalar("text_" + i, String.class);
        }
        return query.getResultList().stream().map(row -> row(name, source, row)).toList();
    }

    private static HitRow row(SearchSource name, Source source, Tuple row) {
        List<String> texts = new ArrayList<>();
        for (int i = 0; i < source.texts().size(); i++) {
            texts.add(row.get("text_" + i, String.class));
        }
        String status = row.get("status", String.class);
        TicketSummary ticket = source.ticket() == null ? null
                : new TicketSummary(row.get("ticket_id", UUID.class), row.get("reference", String.class),
                        row.get("subject", String.class), status, row.get("priority_code", String.class));
        return new HitRow(name, row.get("id", UUID.class), row.get("title", String.class),
                row.get("occurred_at", Instant.class), row.get("category_id", UUID.class), ticket,
                ticket == null ? status : null, texts);
    }

    @SuppressWarnings("unchecked")
    private NativeQuery<Tuple> query(String sql, Map<String, Consumer<NativeQuery<Tuple>>> parameters) {
        NativeQuery<Tuple> query = entityManager.createNativeQuery(sql, Tuple.class).unwrap(NativeQuery.class);
        parameters.values().forEach(bind -> bind.accept(query));
        return query;
    }
}
