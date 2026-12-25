package com.itsupport.commandcenter.search;

import static org.assertj.core.api.Assertions.assertThat;

import com.itsupport.commandcenter.search.application.SearchHitView;
import com.itsupport.commandcenter.search.application.SearchQueryService;
import com.itsupport.commandcenter.search.application.SimilarTicketsQueryService;
import com.itsupport.commandcenter.search.application.query.AdvancedSearchQuery;
import java.time.Duration;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.LongStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * AC-3 of TASK-039: a search answers in less than 500 ms with 50,000 tickets on PostgreSQL. The
 * container is this class's own, so the fixture never slows or disturbs other tests.
 *
 * <p>The words are drawn unevenly from 5,000: {@code term0} is in nearly every record and high
 * numbers are rare, as in real text.
 */
@SpringBootTest
@Testcontainers
@ActiveProfiles("test")
@DirtiesContext
class SearchPerformanceIT {

    private static final Logger LOG = LoggerFactory.getLogger(SearchPerformanceIT.class);
    private static final Duration LIMIT = Duration.ofMillis(500);
    private static final int RUNS = 9;

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.datasource.hikari.maximum-pool-size", () -> "4");
        registry.add("spring.datasource.hikari.minimum-idle", () -> "1");
    }

    @Autowired
    private SearchQueryService queries;
    @Autowired
    private SimilarTicketsQueryService similar;

    @BeforeAll
    static void fixture(@Autowired JdbcTemplate jdbc) {
        jdbc.execute("""
                -- row_number only keeps the call from looking the same for every row. plpgsql keeps the plan.
                CREATE FUNCTION pg_temp.words(how_many integer, row_number integer) RETURNS text
                LANGUAGE plpgsql VOLATILE AS
                $$ BEGIN RETURN (SELECT string_agg('term' || floor(power(random(), 3) * 5000)::int, ' ')
                   FROM generate_series(1, how_many)); END $$;
                -- Filled first and indexed afterwards, which is much faster; the definitions stay the migrations' own.
                CREATE TEMP TABLE gin_indexes AS
                    SELECT indexname, indexdef FROM pg_indexes WHERE indexdef LIKE '% USING gin %';
                DO $$ DECLARE i record; BEGIN
                    FOR i IN SELECT * FROM gin_indexes LOOP EXECUTE 'DROP INDEX ' || i.indexname; END LOOP; END $$;
                SELECT setseed(0.42);
                INSERT INTO tickets (id, easyvista_reference, subject, description, error_message, priority_code, status,
                        received_at, created_at, created_by, updated_at, updated_by, version)
                    SELECT gen_random_uuid(), 'EV-' || n, pg_temp.words(6, n), pg_temp.words(60, n),
                           pg_temp.words(15, n), 'P' || (1 + n % 5),
                           CASE WHEN n % 10 < 8 THEN 'RESOLVED' ELSE 'IN_PROGRESS' END,
                           now() - n * interval '10 minutes', now(), 'fixture', now(), 'fixture', 0
                    FROM generate_series(1, 50000) n;
                INSERT INTO ticket_resolution_cycles (id, ticket_id, cycle_number, opened_at, closed_at, created_at,
                        created_by, updated_at, updated_by, version)
                    SELECT gen_random_uuid(), id, 1, received_at, CASE WHEN status = 'RESOLVED' THEN now() END, now(),
                           'fixture', now(), 'fixture', 0
                    FROM tickets;
                INSERT INTO ticket_investigations (id, ticket_id, cycle_id, title, investigation_status, symptoms, notes,
                        root_cause, created_at, created_by, updated_at, updated_by, version)
                    SELECT gen_random_uuid(), ticket_id, id, pg_temp.words(6, 1), 'OPEN', pg_temp.words(20, 1),
                           pg_temp.words(40, 1), pg_temp.words(15, 1), opened_at, 'fixture', now(), 'fixture', 0
                    FROM ticket_resolution_cycles;
                INSERT INTO ticket_resolutions (id, cycle_id, ticket_id, resolved_at, resolved_by, summary, root_cause,
                        solution, calendar_seconds, sla_outcome, created_at, created_by)
                    SELECT gen_random_uuid(), id, ticket_id, opened_at, 'fixture', pg_temp.words(12, 1),
                           pg_temp.words(15, 1), pg_temp.words(30, 1), 600, 'NOT_CONFIGURED', now(), 'fixture'
                    FROM ticket_resolution_cycles WHERE closed_at IS NOT NULL;
                INSERT INTO knowledge_articles (id, title, summary, problem, solution, article_status, created_at,
                        created_by, updated_at, updated_by, version)
                    SELECT gen_random_uuid(), pg_temp.words(6, n), pg_temp.words(20, n), pg_temp.words(60, n),
                           pg_temp.words(120, n), 'DRAFT', now() - n * interval '2 hours', 'fixture', now(), 'fixture', 0
                    FROM generate_series(1, 5000) n;
                DO $$ DECLARE i record; BEGIN
                    FOR i IN SELECT * FROM gin_indexes LOOP EXECUTE i.indexdef; END LOOP; END $$;
                """);
        // What autovacuum does in a running system; here it would start in the middle of the measurements.
        jdbc.execute("VACUUM ANALYZE");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM tickets", Integer.class)).isEqualTo(50_000);
        assertThat(jdbc.queryForObject("SELECT COUNT(DISTINCT description) FROM tickets", Integer.class))
                .isGreaterThan(49_000);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', textBlock = """
            one rare word            | term4321
            one common word          | term100
            several words            | term40 term75 term300
            phrase                   | "term20 term35"
            alternatives, exclusion  | term900 term20 or term1500 -term30
            reference                | EV-31234
            """)
    void shouldAnswerWithinTheLimit(String name, String text) {
        assertThat(median(name, AdvancedSearchQuery.text(text))).isLessThan(LIMIT);
    }

    @Test
    void shouldAnswerWithinTheLimitWithFilters() {
        assertThat(median("filters", new AdvancedSearchQuery("term10 term50", null, Set.of("RESOLVED"),
                Set.of("P1", "P2"), null, null, null, null, false))).isLessThan(LIMIT);
    }

    /**
     * Beyond the 500 ms target: a word that a quarter to nearly all of the 145,000 records hold, where
     * counting the matches alone takes over 300 ms. Measured 0.4 to 0.9 s; ranking every match took 4.4 s.
     */
    @ParameterizedTest
    @ValueSource(strings = {"term0", "term3", "term10", "\"term3 term8\""})
    void shouldStayUsableForWordsInAGreatPartOfTheRecords(String text) {
        assertThat(median("very broad, " + text, AdvancedSearchQuery.text(text))).isLessThan(Duration.ofSeconds(3));
    }

    /** Only the newest 1,000 matches are ranked: the pages go on after them, newest first. */
    @Test
    void shouldPageOnPastTheRankedMatches() {
        List<SearchHitView> lastRanked = page("term0", 49);
        List<SearchHitView> firstUnranked = page("term0", 50);
        List<SearchHitView> next = page("term0", 51);

        assertThat(Stream.of(lastRanked, firstUnranked, next).flatMap(List::stream).map(SearchHitView::id))
                .hasSize(60).doesNotHaveDuplicates();
        assertThat(Stream.concat(firstUnranked.stream(), next.stream()).map(SearchHitView::occurredAt))
                .isSortedAccordingTo(Comparator.reverseOrder());
        assertThat(lastRanked).allSatisfy(hit -> assertThat(hit.occurredAt())
                .isAfterOrEqualTo(firstUnranked.getFirst().occurredAt()));
    }

    private List<SearchHitView> page(String text, int number) {
        return queries.search(AdvancedSearchQuery.text(text), PageRequest.of(number, 20)).getContent();
    }

    /**
     * TASK-041: a ticket of the fixture asks for up to 6 + 8 words, usually with very common ones among
     * them. Measured 0.2 to 0.35 s. No target is set for it; the limit is wide so that only a real
     * regression, such as reading the text of every ticket, goes past it on a slower machine.
     */
    @Test
    void shouldFindSimilarTicketsWithoutADelayThatIsFelt(@Autowired JdbcTemplate jdbc) {
        for (int number : new int[] {9, 25_019, 49_999}) {
            UUID ticket = jdbc.queryForObject("SELECT id FROM tickets WHERE easyvista_reference = ?", UUID.class,
                    "EV-" + number);
            assertThat(similar.similarTo(ticket, 5)).hasSize(5);
            assertThat(median("similar to EV-" + number, 5, () -> similar.similarTo(ticket, 5)))
                    .isLessThan(Duration.ofSeconds(2));
        }
    }

    @Test
    void shouldReadTheFullTextIndexes(@Autowired JdbcTemplate jdbc) {
        for (String[] table : new String[][] {{"tickets", "ix_tickets_search"},
                {"ticket_investigations", "ix_investigations_search"}, {"ticket_resolutions", "ix_resolutions_search"},
                {"knowledge_articles", "ix_ka_search"}}) {
            String plan = String.join("\n", jdbc.queryForList("EXPLAIN ANALYZE SELECT x.id FROM " + table[0]
                    + " x WHERE x.search_vector @@ websearch_to_tsquery('simple', '\"term4321\"')", String.class));
            LOG.info("Plan for {}:\n{}", table[0], plan);
            assertThat(plan).contains(table[1]);
        }
    }

    /** The median of several runs after a warm-up: one pause of the machine does not decide the result. */
    private Duration median(String name, AdvancedSearchQuery query) {
        Page<SearchHitView> page = queries.search(query, PageRequest.of(0, 20));
        assertThat(page.getContent()).isNotEmpty();
        return median(name, page.getTotalElements(), () -> queries.search(query, PageRequest.of(0, 20)));
    }

    private static Duration median(String name, long matches, Runnable search) {
        long[] nanos = LongStream.range(0, RUNS).map(run -> {
            long start = System.nanoTime();
            search.run();
            return System.nanoTime() - start;
        }).sorted().toArray();
        Duration median = Duration.ofNanos(nanos[RUNS / 2]);
        LOG.info("Search timing, {}: {} matches, median {} ms, slowest {} ms", name, matches,
                median.toMillis(), Duration.ofNanos(nanos[RUNS - 1]).toMillis());
        return median;
    }
}
