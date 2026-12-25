package com.itsupport.commandcenter.search.infrastructure;

import com.itsupport.commandcenter.search.application.SearchHitView.TicketSummary;
import com.itsupport.commandcenter.search.application.SimilarTicketView;
import com.itsupport.commandcenter.search.application.SimilarTicketView.Article;
import com.itsupport.commandcenter.search.application.SimilarTicketView.Match;
import com.itsupport.commandcenter.search.application.SimilarTicketView.PastResolution;
import com.itsupport.commandcenter.search.application.port.SimilarTicketsPort;
import com.itsupport.commandcenter.search.domain.SearchText;
import com.itsupport.commandcenter.search.domain.SearchText.Alternative;
import com.itsupport.commandcenter.search.domain.SimilarityScore;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Tuple;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.IntFunction;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.hibernate.query.NativeQuery;
import org.springframework.stereotype.Repository;

/**
 * Similar tickets on both vendors: portable SQL around the full-text condition of the vendor's
 * {@link NativeSearch}. Each word is looked up on its own in the full-text index, so the text of a
 * ticket is never read to rank it. Every SQL fragment is a constant of this package or a number;
 * values are bound parameters.
 */
@Repository
class SimilarTicketsAdapter implements SimilarTicketsPort {

    /** Column Oracle Text declares the ticket index on; the index covers every text field. */
    private static final String INDEXED_COLUMN = "subject";

    private static final String OLD_TICKET =
            " AND x.id <> :ticketId AND COALESCE(x.status_before_archive, x.status) = 'RESOLVED'";

    private static final String CASES = """
            SELECT t.id, t.easyvista_reference, t.subject, t.status, t.priority_code, t.description,
                   t.error_message, t.category_id, t.subcategory_id, r.summary, r.root_cause, r.solution,
                   r.resolved_at, r.calendar_seconds, r.business_seconds, r.sla_outcome
              FROM tickets t
              JOIN ticket_resolutions r ON r.ticket_id = t.id
              JOIN ticket_resolution_cycles c ON c.id = r.cycle_id
             WHERE t.id IN (:ids)
               AND NOT EXISTS (SELECT 1 FROM ticket_resolutions newer WHERE newer.supersedes_id = r.id)
             ORDER BY c.cycle_number, r.created_at""";

    private static final String INVESTIGATED_CAUSES = """
            SELECT i.ticket_id, i.root_cause
              FROM ticket_investigations i
             WHERE i.ticket_id IN (:ids) AND i.root_cause IS NOT NULL
             ORDER BY i.created_at, i.id""";

    private static final String ARTICLES = """
            SELECT k.ticket_id, a.id, a.title, a.article_status
              FROM (SELECT l.ticket_id, l.article_id FROM knowledge_article_tickets l WHERE l.ticket_id IN (:ids)
                    UNION
                    SELECT s.source_ticket_id, s.id FROM knowledge_articles s WHERE s.source_ticket_id IN (:ids)) k
              JOIN knowledge_articles a ON a.id = k.article_id
             WHERE a.article_status <> 'ARCHIVED'
             ORDER BY a.title, a.id""";

    private final NativeSearch fullText;

    @PersistenceContext
    private EntityManager entityManager;

    SimilarTicketsAdapter(NativeSearch fullText) {
        this.fullText = fullText;
    }

    @Override
    public List<Long> frequencies(UUID ticketId, List<String> words) {
        String sql = eachWord(words.size(), word -> "SELECT " + word + " AS word, COUNT(*) AS tickets"
                + matching(word) + OLD_TICKET);
        NativeQuery<Tuple> query = query(sql)
                .addScalar("word", Integer.class)
                .addScalar("tickets", Long.class)
                .setParameter("ticketId", ticketId, UUID.class);
        Long[] frequencies = new Long[words.size()];
        bindWords(query, words).getResultList()
                .forEach(row -> frequencies[row.get("word", Integer.class)] = row.get("tickets", Long.class));
        return Arrays.asList(frequencies);
    }

    @Override
    public List<UUID> mostSimilar(Subject subject, int limit) {
        boolean tagged = !subject.tagIds().isEmpty();
        String words = eachWord(subject.words().size(), word -> "SELECT x.id AS id, "
                + subject.words().get(word).points() + " AS points" + matching(word) + OLD_TICKET);
        String sql = "SELECT s.id FROM (SELECT t.id AS id, t.received_at AS received_at, w.points"
                + categoryPoints(subject)
                + (tagged ? " + COALESCE(g.shared, 0) * " + SimilarityScore.tagPoints(subject.tagIds().size()) : "")
                + " AS score FROM (SELECT m.id AS id, SUM(m.points) AS points FROM (" + words + ") m GROUP BY m.id) w"
                + " JOIN tickets t ON t.id = w.id"
                + (tagged ? " LEFT JOIN (SELECT tt.ticket_id AS ticket_id, COUNT(*) AS shared FROM ticket_tags tt"
                        + " WHERE tt.tag_id IN (:tagIds) GROUP BY tt.ticket_id) g ON g.ticket_id = t.id" : "")
                + ") s WHERE s.score >= " + SimilarityScore.MINIMUM
                + " ORDER BY s.score DESC, s.received_at DESC, s.id DESC";
        NativeQuery<Tuple> query = query(sql)
                .addScalar("id", UUID.class)
                .setParameter("ticketId", subject.ticketId(), UUID.class);
        if (subject.categoryId() != null) {
            query.setParameter("categoryId", subject.categoryId(), UUID.class);
        }
        if (subject.subcategoryId() != null) {
            query.setParameter("subcategoryId", subject.subcategoryId(), UUID.class);
        }
        if (tagged) {
            query.setParameterList("tagIds", subject.tagIds(), UUID.class);
        }
        return bindWords(query, wordsOf(subject)).setMaxResults(limit).getResultList().stream()
                .map(row -> row.get("id", UUID.class)).toList();
    }

    private static String categoryPoints(Subject subject) {
        if (subject.categoryId() == null) {
            return "";
        }
        return subject.subcategoryId() == null
                ? " + CASE WHEN t.category_id = :categoryId THEN " + SimilarityScore.SAME_CATEGORY + " ELSE 0 END"
                : " + CASE WHEN t.subcategory_id = :subcategoryId THEN " + SimilarityScore.SAME_CATEGORY
                        + " WHEN t.category_id = :categoryId THEN " + SimilarityScore.RELATED_CATEGORY + " ELSE 0 END";
    }

    @Override
    public List<SimilarTicketView> cases(Subject subject, List<UUID> ids) {
        Map<UUID, List<String>> words = sharedWords(subject, ids);
        Map<UUID, List<UUID>> tags = sharedTags(subject, ids);
        Map<UUID, String> causes = investigatedCauses(ids);
        Map<UUID, List<Article>> articles = articles(ids);
        Map<UUID, SimilarTicketView> cases = new HashMap<>();
        // Oldest cycle first: the last one stays.
        query(CASES)
                .addScalar("id", UUID.class)
                .addScalar("easyvista_reference", String.class)
                .addScalar("subject", String.class)
                .addScalar("status", String.class)
                .addScalar("priority_code", String.class)
                .addScalar("description", String.class)
                .addScalar("error_message", String.class)
                .addScalar("category_id", UUID.class)
                .addScalar("subcategory_id", UUID.class)
                .addScalar("summary", String.class)
                .addScalar("root_cause", String.class)
                .addScalar("solution", String.class)
                .addScalar("resolved_at", Instant.class)
                .addScalar("calendar_seconds", Long.class)
                .addScalar("business_seconds", Long.class)
                .addScalar("sla_outcome", String.class)
                .setParameterList("ids", ids, UUID.class)
                .getResultList()
                .forEach(row -> {
                    UUID id = row.get("id", UUID.class);
                    Match match = new Match(words.getOrDefault(id, List.of()), sharedCategory(subject, row),
                            tags.getOrDefault(id, List.of()));
                    cases.put(id, view(row, match, causes.get(id), articles.getOrDefault(id, List.of())));
                });
        return ids.stream().map(cases::get).filter(Objects::nonNull).toList();
    }

    private static SimilarTicketView view(Tuple row, Match match, String investigatedCause, List<Article> articles) {
        String cause = row.get("root_cause", String.class);
        return new SimilarTicketView(
                new TicketSummary(row.get("id", UUID.class), row.get("easyvista_reference", String.class),
                        row.get("subject", String.class), row.get("status", String.class),
                        row.get("priority_code", String.class)),
                row.get("description", String.class), row.get("error_message", String.class), match,
                new PastResolution(row.get("summary", String.class),
                        cause == null || cause.isBlank() ? investigatedCause : cause,
                        row.get("solution", String.class), row.get("resolved_at", Instant.class),
                        row.get("calendar_seconds", Long.class), row.get("business_seconds", Long.class),
                        row.get("sla_outcome", String.class)),
                articles);
    }

    private static UUID sharedCategory(Subject subject, Tuple row) {
        if (subject.subcategoryId() != null
                && subject.subcategoryId().equals(row.get("subcategory_id", UUID.class))) {
            return subject.subcategoryId();
        }
        return subject.categoryId() != null && subject.categoryId().equals(row.get("category_id", UUID.class))
                ? subject.categoryId() : null;
    }

    private Map<UUID, List<String>> sharedWords(Subject subject, List<UUID> ids) {
        List<String> words = wordsOf(subject);
        String sql = eachWord(words.size(), word -> "SELECT " + word + " AS word, x.id AS id" + matching(word)
                + " AND x.id IN (:ids)");
        NativeQuery<Tuple> query = query("SELECT m.word, m.id FROM (" + sql + ") m ORDER BY m.word")
                .addScalar("word", Integer.class)
                .addScalar("id", UUID.class)
                .setParameterList("ids", ids, UUID.class);
        return bindWords(query, words).getResultList().stream().collect(Collectors.groupingBy(
                row -> row.get("id", UUID.class),
                Collectors.mapping(row -> words.get(row.get("word", Integer.class)), Collectors.toList())));
    }

    private Map<UUID, List<UUID>> sharedTags(Subject subject, List<UUID> ids) {
        if (subject.tagIds().isEmpty()) {
            return Map.of();
        }
        return query("SELECT tt.ticket_id, tt.tag_id FROM ticket_tags tt"
                + " WHERE tt.ticket_id IN (:ids) AND tt.tag_id IN (:tagIds) ORDER BY tt.tag_id")
                .addScalar("ticket_id", UUID.class)
                .addScalar("tag_id", UUID.class)
                .setParameterList("ids", ids, UUID.class)
                .setParameterList("tagIds", subject.tagIds(), UUID.class)
                .getResultList().stream().collect(Collectors.groupingBy(row -> row.get("ticket_id", UUID.class),
                        Collectors.mapping(row -> row.get("tag_id", UUID.class), Collectors.toList())));
    }

    /** The newest root cause an investigation of each ticket found. */
    private Map<UUID, String> investigatedCauses(List<UUID> ids) {
        Map<UUID, String> causes = new HashMap<>();
        query(INVESTIGATED_CAUSES)
                .addScalar("ticket_id", UUID.class)
                .addScalar("root_cause", String.class)
                .setParameterList("ids", ids, UUID.class)
                .getResultList()
                .forEach(row -> {
                    String cause = row.get("root_cause", String.class);
                    if (!cause.isBlank()) {
                        causes.put(row.get("ticket_id", UUID.class), cause);
                    }
                });
        return causes;
    }

    private Map<UUID, List<Article>> articles(List<UUID> ids) {
        return query(ARTICLES)
                .addScalar("ticket_id", UUID.class)
                .addScalar("id", UUID.class)
                .addScalar("title", String.class)
                .addScalar("article_status", String.class)
                .setParameterList("ids", ids, UUID.class)
                .getResultList().stream().collect(Collectors.groupingBy(row -> row.get("ticket_id", UUID.class),
                        Collectors.mapping(row -> new Article(row.get("id", UUID.class),
                                row.get("title", String.class), row.get("article_status", String.class)),
                                Collectors.toCollection(ArrayList::new))));
    }

    private static List<String> wordsOf(Subject subject) {
        return subject.words().stream().map(WeightedWord::word).toList();
    }

    /** One SELECT for each word, by its position. */
    private static String eachWord(int words, IntFunction<String> select) {
        return IntStream.range(0, words).mapToObj(select).collect(Collectors.joining(" UNION ALL "));
    }

    private String matching(int word) {
        return " FROM tickets x WHERE " + fullText.matchCondition(INDEXED_COLUMN, "q" + word);
    }

    private NativeQuery<Tuple> bindWords(NativeQuery<Tuple> query, List<String> words) {
        for (int i = 0; i < words.size(); i++) {
            SearchText word = new SearchText(List.of(new Alternative(List.of(words.get(i)), List.of())));
            query.setParameter("q" + i, fullText.fullTextQuery(word), String.class);
        }
        return query;
    }

    @SuppressWarnings("unchecked")
    private NativeQuery<Tuple> query(String sql) {
        return entityManager.createNativeQuery(sql, Tuple.class).unwrap(NativeQuery.class);
    }
}
