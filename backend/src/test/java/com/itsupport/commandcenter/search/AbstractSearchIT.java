package com.itsupport.commandcenter.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import com.itsupport.commandcenter.catalog.application.CatalogCommandService;
import com.itsupport.commandcenter.catalog.application.command.CreateCategoryCommand;
import com.itsupport.commandcenter.catalog.application.command.CreateTagCommand;
import com.itsupport.commandcenter.investigation.application.InvestigationCommandService;
import com.itsupport.commandcenter.investigation.application.command.InvestigationCommands.InvestigationFields;
import com.itsupport.commandcenter.investigation.application.command.InvestigationCommands.RecordInvestigationCommand;
import com.itsupport.commandcenter.knowledge.application.ArticleViews.ArticleView;
import com.itsupport.commandcenter.knowledge.application.KnowledgeCommandService;
import com.itsupport.commandcenter.knowledge.application.command.ArticleCommands.ArticleFields;
import com.itsupport.commandcenter.knowledge.application.command.ArticleCommands.ChangeArticleStatusCommand;
import com.itsupport.commandcenter.knowledge.application.command.ArticleCommands.CreateArticleCommand;
import com.itsupport.commandcenter.resolution.application.ResolutionCommandService;
import com.itsupport.commandcenter.resolution.application.ResolutionQueryService;
import com.itsupport.commandcenter.resolution.application.ResolutionViews.ResolutionView;
import com.itsupport.commandcenter.resolution.application.command.CorrectResolutionCommand;
import com.itsupport.commandcenter.search.application.SearchHitView;
import com.itsupport.commandcenter.search.application.SearchQueryService;
import com.itsupport.commandcenter.search.application.query.AdvancedSearchQuery;
import com.itsupport.commandcenter.search.application.query.SearchSource;
import com.itsupport.commandcenter.ticket.application.TicketCommandService;
import com.itsupport.commandcenter.ticket.application.TicketView;
import com.itsupport.commandcenter.ticket.application.command.ArchiveTicketCommand;
import com.itsupport.commandcenter.ticket.application.command.ChangeTicketStatusCommand;
import com.itsupport.commandcenter.ticket.application.command.RegisterTicketCommand;
import com.itsupport.commandcenter.ticket.domain.TicketStatus;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/**
 * TASK-039 on the full application and one vendor's database: multi-keyword and phrase search (AC-1),
 * paging and sorting (AC-2). Both vendors run the same tests. Each test searches for words made up
 * for it, so rows of other tests never match.
 */
@SpringBootTest
abstract class AbstractSearchIT {

    static final Instant RECEIVED = Instant.now().minus(3, ChronoUnit.DAYS).truncatedTo(ChronoUnit.MILLIS);

    @Autowired
    private SearchQueryService queries;
    @Autowired
    private TicketCommandService tickets;
    @Autowired
    private InvestigationCommandService investigations;
    @Autowired
    private ResolutionQueryService resolutions;
    @Autowired
    private ResolutionCommandService corrections;
    @Autowired
    private KnowledgeCommandService articles;
    @Autowired
    private CatalogCommandService catalog;

    final List<UUID> articleIds = new ArrayList<>();
    final List<UUID> ticketIds = new ArrayList<>();
    final List<UUID> tagIds = new ArrayList<>();
    final List<UUID> categoryIds = new ArrayList<>();

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    // ---------------------------------------------------------------- sources

    @Test
    void shouldFindAWordInEverySourceAndSayWhereItIs() {
        String word = word();
        TicketView ticket = register(word + " offline", "Since " + word + " this morning", RECEIVED);
        UUID investigation = investigate(ticket, new InvestigationFields("Look", null, "Noted " + word, null, null,
                null));
        ResolutionView resolution = resolve(ticket, "Replaced " + word);
        UUID article = article("Printer", "How to fix " + word).id();

        Page<SearchHitView> page = search(AdvancedSearchQuery.text(word), PageRequest.of(0, 10));

        assertThat(ids(page)).containsExactlyInAnyOrder(ticket.id(), investigation, resolution.id(), article);
        assertThat(hit(page, SearchSource.TICKET)).satisfies(hit -> {
            assertThat(hit.title()).isEqualTo(word + " offline");
            assertThat(hit.excerpt()).isEqualTo("Since " + word + " this morning");
            assertThat(hit.occurredAt()).isEqualTo(RECEIVED);
            assertThat(hit.articleStatus()).isNull();
        });
        assertThat(hit(page, SearchSource.INVESTIGATION)).satisfies(hit -> {
            assertThat(hit.title()).isEqualTo("Look");
            assertThat(hit.excerpt()).isEqualTo("Noted " + word);
        });
        assertThat(hit(page, SearchSource.RESOLUTION)).satisfies(hit -> {
            assertThat(hit.title()).isEqualTo(word + " offline");
            assertThat(hit.excerpt()).isEqualTo("Replaced " + word);
            assertThat(hit.occurredAt()).isEqualTo(resolution.resolvedAt());
        });
        assertThat(page.getContent()).filteredOn(hit -> hit.source() != SearchSource.ARTICLE)
                .allSatisfy(hit -> {
                    assertThat(hit.ticket().id()).isEqualTo(ticket.id());
                    assertThat(hit.ticket().easyVistaReference()).isEqualTo(ticket.easyVistaReference());
                    assertThat(hit.ticket().status()).isEqualTo("RESOLVED");
                    assertThat(hit.ticket().priorityCode()).isEqualTo("P5");
                });
        assertThat(hit(page, SearchSource.ARTICLE)).satisfies(hit -> {
            assertThat(hit.title()).isEqualTo("Printer");
            assertThat(hit.excerpt()).isEqualTo("How to fix " + word);
            assertThat(hit.articleStatus()).isEqualTo("DRAFT");
            assertThat(hit.ticket()).isNull();
        });
    }

    @Test
    void shouldFindEveryFieldTheRequirementsList() {
        String error = word();
        String cause = word();
        TicketView ticket = asOwner(() -> tickets.register(new RegisterTicketCommand("EV-" + word(), "Printer", "P5",
                RECEIVED, null, "Code " + error, null, null, null, null)));
        ticketIds.add(ticket.id());
        UUID investigation = investigate(ticket, new InvestigationFields("Look", null, null, null, "Bad " + cause,
                null));

        assertThat(found(ticket.easyVistaReference())).containsExactly(ticket.id());
        assertThat(found(error)).containsExactly(ticket.id());
        assertThat(found(cause.toUpperCase())).containsExactly(investigation);
    }

    @Test
    void shouldReturnOnlyTheResolutionInForce() {
        String wrong = word();
        String right = word();
        TicketView ticket = register("Printer", null, RECEIVED);
        ResolutionView first = resolve(ticket, "Changed " + wrong);

        UUID corrected = asOwner(() -> corrections.correct(new CorrectResolutionCommand(first.id(),
                "Changed " + right, null, null))).id();

        assertThat(found(right)).containsExactly(corrected);
        assertThat(search(new AdvancedSearchQuery(wrong, Set.of(SearchSource.RESOLUTION), null, null, null, null,
                null, null, false), PageRequest.of(0, 10))).isEmpty();
    }

    // ---------------------------------------------------------------- AC-1: multi-keyword AND / phrase

    @Test
    void shouldCombineWordsPhrasesAlternativesAndExclusions() {
        String red = word();
        String blue = word();
        UUID both = register(red + " " + blue, null, RECEIVED).id();
        UUID apart = register(red, "something " + blue, RECEIVED).id();
        UUID redOnly = register(red, null, RECEIVED).id();
        UUID blueOnly = article("Printer", blue).id();

        assertThat(found(red + " " + blue)).containsExactlyInAnyOrder(both, apart);
        assertThat(found("\"" + red + " " + blue + "\"")).containsExactly(both);
        assertThat(found("\"" + blue + " " + red + "\"")).isEmpty();
        assertThat(found(red + " or " + blue)).containsExactlyInAnyOrder(both, apart, redOnly, blueOnly);
        assertThat(found(red + " -" + blue)).containsExactly(redOnly);
        assertThat(found(red + " " + word())).isEmpty();
    }

    @Test
    void shouldFindAccentedAndCommonWords() {
        String word = word();
        UUID id = register("Printer " + word, "impressão do relatório", RECEIVED).id();

        assertThat(found(word + " impressão do")).containsExactly(id);
        assertThat(found(word + " IMPRESSÃO")).containsExactly(id);
    }

    @Test
    void shouldTreatEnglishStopWordsAndFieldNamesAsOrdinaryWords() {
        String word = word();
        TicketView ticket = register("Printer " + word, "Off the grid", RECEIVED);
        UUID investigation = investigate(ticket, new InvestigationFields("Look " + word, null, null, null, null, null));
        UUID resolution = resolve(ticket, "Changed " + word).id();

        assertThat(found(word)).containsExactlyInAnyOrder(ticket.id(), investigation, resolution);
        assertThat(found(word + " the")).containsExactly(ticket.id());
        assertThat(found("\"off the grid\" " + word)).containsExactly(ticket.id());
        for (String column : List.of("subject", "description", "title", "findings", "summary", "solution")) {
            assertThat(found(word + " " + column)).as(column).isEmpty();
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"}) OR {a", "a}", "%", "50%", "\"", "\"open", "& | !", "NEAR((a,b),1)", "a:*", "' OR 1=1 --",
        "$?{}[]()\\", "-", "or", "about(vpn)", "-only", "a\u0000b", "a or -b"})
    void shouldAcceptAnyInputWithoutAnError(String typed) {
        assertThatCode(() -> found(typed)).doesNotThrowAnyException();
    }

    // ---------------------------------------------------------------- filters

    @Test
    void shouldFilterTheMatches() {
        String word = word();
        UUID category = asOwner(() -> catalog.createCategory(new CreateCategoryCommand(null, "S " + word, null, 1)))
                .id();
        UUID subcategory = asOwner(() -> catalog.createCategory(new CreateCategoryCommand(category, "Sub " + word,
                null, 1))).id();
        categoryIds.addAll(List.of(subcategory, category));
        UUID tag = asOwner(() -> catalog.createTag(new CreateTagCommand(word, null))).id();
        tagIds.add(tag);
        TicketView classified = asOwner(() -> tickets.register(new RegisterTicketCommand("EV-" + word(), word, "P1",
                RECEIVED, null, null, null, category, subcategory, List.of(tag))));
        ticketIds.add(classified.id());
        UUID plain = register(word, null, RECEIVED.minus(1, ChronoUnit.DAYS)).id();
        UUID article = create(new ArticleFields(word, null, null, null, null, null, null, null, null, category,
                List.of(tag), null)).id();

        assertThat(ids(filtered(word, Set.of(SearchSource.TICKET), null, null, null, null)))
                .containsExactlyInAnyOrder(classified.id(), plain);
        assertThat(ids(filtered(word, Set.of(SearchSource.ARTICLE, SearchSource.RESOLUTION), null, null, null, null)))
                .containsExactly(article);
        assertThat(ids(filtered(word, null, Set.of("P1", "P2"), null, null, null))).containsExactly(classified.id());
        assertThat(ids(filtered(word, Set.of(SearchSource.ARTICLE), Set.of("P1"), null, null, null))).isEmpty();
        assertThat(ids(filtered(word, null, null, category, null, null)))
                .containsExactlyInAnyOrder(classified.id(), article);
        assertThat(ids(filtered(word, null, null, subcategory, null, null))).containsExactly(classified.id());
        assertThat(ids(search(new AdvancedSearchQuery(word, null, null, null, null, tag, null, null, false),
                PageRequest.of(0, 10)))).containsExactlyInAnyOrder(classified.id(), article);
        assertThat(ids(search(new AdvancedSearchQuery(word, null, Set.of("NEW"), null, null, null, null, null, false),
                PageRequest.of(0, 10)))).containsExactlyInAnyOrder(classified.id(), plain);
        // From is included, to is not.
        assertThat(ids(filtered(word, null, null, null, RECEIVED, RECEIVED.plusMillis(1))))
                .containsExactly(classified.id());
        assertThat(ids(filtered(word, null, null, null, null, RECEIVED))).containsExactly(plain);
    }

    @Test
    void shouldHideArchivedRecordsUnlessAsked() {
        String word = word();
        TicketView ticket = register(word, null, RECEIVED);
        UUID investigation = investigate(ticket, new InvestigationFields(word, null, null, null, null, null));
        asOwner(() -> tickets.archive(new ArchiveTicketCommand(ticket.id(), ticket.version(), null, null)));
        ArticleView article = article("Printer", word);
        asOwner(() -> articles.archive(new ChangeArticleStatusCommand(article.id(), article.version())));

        assertThat(found(word)).isEmpty();
        assertThat(ids(search(new AdvancedSearchQuery(word, null, null, null, null, null, null, null, true),
                PageRequest.of(0, 10)))).containsExactlyInAnyOrder(ticket.id(), investigation, article.id());
        assertThat(ids(search(new AdvancedSearchQuery(word, null, Set.of("ARCHIVED"), null, null, null, null, null,
                false), PageRequest.of(0, 10)))).containsExactlyInAnyOrder(ticket.id(), investigation);
    }

    // ---------------------------------------------------------------- AC-2: pagination and sorting

    @Test
    void shouldReturnTheMostRelevantFirstUnlessASortIsAsked() {
        String word = word();
        UUID often = register("C", (word + " ").repeat(8), RECEIVED.minus(2, ChronoUnit.DAYS)).id();
        UUID once = register("A", word + " and other text", RECEIVED.minus(1, ChronoUnit.DAYS)).id();
        UUID newest = register("B", word + " and other text", RECEIVED).id();

        assertThat(found(word)).containsExactly(often, newest, once);
        assertThat(sorted(word, Sort.by("title"))).containsExactly(once, newest, often);
        assertThat(sorted(word, Sort.by("occurredAt"))).containsExactly(often, once, newest);
        assertThat(sorted(word, Sort.by(Sort.Direction.DESC, "occurredAt"))).containsExactly(newest, once, often);
        assertThat(sorted(word, Sort.by("relevance"))).endsWith(often);
    }

    @Test
    void shouldPageWithoutOverlapOrGapsWhenEveryMatchIsEquallyRelevant() {
        String word = word();
        List<UUID> all = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            all.add(register(word, null, RECEIVED).id());
        }

        List<UUID> paged = new ArrayList<>();
        for (int page = 0; page < 3; page++) {
            Page<SearchHitView> result = search(AdvancedSearchQuery.text(word), PageRequest.of(page, 3));
            assertThat(result.getTotalElements()).isEqualTo(7);
            assertThat(result.getTotalPages()).isEqualTo(3);
            paged.addAll(ids(result));
        }

        assertThat(paged).containsExactlyInAnyOrderElementsOf(all);
        assertThat(found(word)).isEqualTo(paged);
        for (int beyond : new int[] {5, Integer.MAX_VALUE}) {
            Page<SearchHitView> result = search(AdvancedSearchQuery.text(word), PageRequest.of(beyond, 3));
            assertThat(result.getContent()).isEmpty();
            assertThat(result.getTotalElements()).isEqualTo(7);
        }
    }

    // ---------------------------------------------------------------- helpers

    TicketView register(String subject, String description, Instant receivedAt) {
        TicketView ticket = asOwner(() -> tickets.register(new RegisterTicketCommand("EV-" + word(), subject, "P5",
                receivedAt, description, null, null, null, null, null)));
        ticketIds.add(ticket.id());
        return ticket;
    }

    private UUID investigate(TicketView ticket, InvestigationFields fields) {
        return asOwner(() -> investigations.record(new RecordInvestigationCommand(ticket.id(), fields))).id();
    }

    private ResolutionView resolve(TicketView ticket, String summary) {
        asOwner(() -> tickets.changeStatus(new ChangeTicketStatusCommand(ticket.id(), ticket.version(),
                TicketStatus.RESOLVED, summary, null)));
        return resolutions.cycles(ticket.id()).getFirst().resolutions().getFirst();
    }

    private ArticleView article(String title, String solution) {
        return create(new ArticleFields(title, null, null, null, null, null, null, solution, null, null, null, null));
    }

    private ArticleView create(ArticleFields fields) {
        ArticleView article = asOwner(() -> articles.create(new CreateArticleCommand(fields)));
        articleIds.add(article.id());
        return article;
    }

    List<UUID> found(String text) {
        return ids(search(AdvancedSearchQuery.text(text), PageRequest.of(0, 20)));
    }

    private List<UUID> sorted(String text, Sort sort) {
        return ids(search(AdvancedSearchQuery.text(text), PageRequest.of(0, 20, sort)));
    }

    private Page<SearchHitView> filtered(String text, Set<SearchSource> sources, Set<String> priorities,
            UUID categoryId, Instant from, Instant to) {
        return search(new AdvancedSearchQuery(text, sources, null, priorities, categoryId, null, from, to, false),
                PageRequest.of(0, 10));
    }

    private Page<SearchHitView> search(AdvancedSearchQuery query, PageRequest page) {
        return queries.search(query, page);
    }

    private static SearchHitView hit(Page<SearchHitView> page, SearchSource source) {
        return page.getContent().stream().filter(hit -> hit.source() == source).findFirst().orElseThrow();
    }

    private static List<UUID> ids(Page<SearchHitView> page) {
        return page.getContent().stream().map(SearchHitView::id).toList();
    }

    /** Letters only: one token for both vendors, and in no other row. */
    static String word() {
        StringBuilder word = new StringBuilder("zq");
        UUID.randomUUID().toString().chars().filter(Character::isLetterOrDigit).limit(14)
                .forEach(c -> word.append((char) ('a' + Character.digit(c, 16))));
        return word.toString();
    }

    static <T> T asOwner(Supplier<T> action) {
        Jwt jwt = Jwt.withTokenValue("test-token").header("alg", "ES256").subject("search-owner").build();
        SecurityContextHolder.getContext().setAuthentication(
                new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority("ROLE_OWNER"))));
        try {
            return action.get();
        } finally {
            SecurityContextHolder.clearContext();
        }
    }
}
