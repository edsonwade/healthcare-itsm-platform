package com.itsupport.commandcenter.knowledge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import com.itsupport.commandcenter.catalog.application.CatalogCommandService;
import com.itsupport.commandcenter.catalog.application.command.CreateCategoryCommand;
import com.itsupport.commandcenter.catalog.application.command.CreateTagCommand;
import com.itsupport.commandcenter.investigation.application.InvestigationCommandService;
import com.itsupport.commandcenter.investigation.application.command.InvestigationCommands.InvestigationFields;
import com.itsupport.commandcenter.investigation.application.command.InvestigationCommands.RecordInvestigationCommand;
import com.itsupport.commandcenter.knowledge.application.ArticleViews.ArticleSummaryView;
import com.itsupport.commandcenter.knowledge.application.ArticleViews.ArticleView;
import com.itsupport.commandcenter.knowledge.application.ArticleViews.RelatedTicketView;
import com.itsupport.commandcenter.knowledge.application.KnowledgeCommandService;
import com.itsupport.commandcenter.knowledge.application.KnowledgeQueryService;
import com.itsupport.commandcenter.knowledge.application.command.ArticleCommands.ArticleFields;
import com.itsupport.commandcenter.knowledge.application.command.ArticleCommands.ChangeArticleStatusCommand;
import com.itsupport.commandcenter.knowledge.application.command.ArticleCommands.CreateArticleCommand;
import com.itsupport.commandcenter.knowledge.application.command.ArticleCommands.CreateArticleFromTicketCommand;
import com.itsupport.commandcenter.knowledge.application.command.ArticleCommands.UpdateArticleCommand;
import com.itsupport.commandcenter.knowledge.application.query.ArticleSearchQuery;
import com.itsupport.commandcenter.ticket.application.TicketCommandService;
import com.itsupport.commandcenter.ticket.application.TicketView;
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
 * TASK-037 on the full application and one vendor's database: full-text search (AC-1) and
 * create-from-ticket (AC-2). Both vendors run the same tests. Each test searches for words made up
 * for it, so rows of other tests never match.
 */
@SpringBootTest
abstract class AbstractKnowledgeIT {

    @Autowired
    private KnowledgeCommandService articles;
    @Autowired
    private KnowledgeQueryService queries;
    @Autowired
    private TicketCommandService tickets;
    @Autowired
    private InvestigationCommandService investigations;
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

    // ---------------------------------------------------------------- AC-1: full-text search

    @Test
    void shouldFindAWordInEveryTextFieldOfAnArticle() {
        List<String> words = new ArrayList<>();
        for (int i = 0; i < 9; i++) {
            words.add(word());
        }
        UUID id = create(new ArticleFields("Title " + words.get(0), "Summary " + words.get(1),
                "Problem " + words.get(2), "Symptoms " + words.get(3), "Cause " + words.get(4),
                "Environment " + words.get(5), "Steps " + words.get(6), "Solution " + words.get(7),
                "Workaround " + words.get(8), null, null, null)).id();

        assertThat(words).allSatisfy(word -> {
            assertThat(found(word)).containsExactly(id);
            assertThat(found(word.toUpperCase())).containsExactly(id);
        });
        // Words of different fields match together; an unknown word matches nothing.
        assertThat(found(words.get(0) + " " + words.get(8))).containsExactly(id);
        assertThat(found(words.get(0) + " " + word())).isEmpty();
        assertThat(found(word())).isEmpty();
    }

    @Test
    void shouldCombineWordsPhrasesAlternativesAndExclusions() {
        String red = word();
        String blue = word();
        UUID both = solution(red + " " + blue).id();
        UUID apart = solution(red + " something " + blue).id();
        UUID redOnly = solution(red).id();
        UUID blueOnly = solution(blue).id();

        assertThat(found(red + " " + blue)).containsExactlyInAnyOrder(both, apart);
        assertThat(found("\"" + red + " " + blue + "\"")).containsExactly(both);
        assertThat(found(red + " or " + blue)).containsExactlyInAnyOrder(both, apart, redOnly, blueOnly);
        assertThat(found(red + " -" + blue)).containsExactly(redOnly);
    }

    @Test
    void shouldTreatCommonWordsAndFieldNamesAsOrdinaryWords() {
        String word = word();
        UUID id = solution(word + " impressão do relatório").id();

        assertThat(found(word + " impressão do")).containsExactly(id);
        assertThat(found(word + " the")).isEmpty();
        assertThat(found(word + " title")).isEmpty();
        assertThat(found(word + " workaround")).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"}) OR {a", "a}", "%", "50%", "\"", "\"open", "& | !", "NEAR((a,b),1)", "a:*", "' OR 1=1 --",
        "$?{}[]()\\", "-", "or", "about(vpn)", "-only"})
    void shouldAcceptAnyInputWithoutAnError(String typed) {
        assertThatCode(() -> found(typed)).doesNotThrowAnyException();
    }

    @Test
    void shouldReindexAnArticleWhenAnyFieldChanges() {
        String before = word();
        String after = word();
        ArticleView article = solution(before);

        ArticleView updated = asOwner(() -> articles.update(new UpdateArticleCommand(article.id(), article.version(),
                fields("Printer", after))));

        assertThat(updated.version()).isGreaterThan(article.version());
        assertThat(found(after)).containsExactly(article.id());
        assertThat(found(before)).isEmpty();
    }

    @Test
    void shouldReturnTheMostRelevantFirstUnlessASortIsAsked() {
        String word = word();
        UUID often = create(fields("B", (word + " ").repeat(8))).id();
        UUID once = create(fields("A", word + " and other text")).id();

        assertThat(found(word)).containsExactly(often, once);
        assertThat(ids(search(ArticleSearchQuery.text(word), PageRequest.of(0, 10, Sort.by("title")))))
                .containsExactly(once, often);
    }

    @Test
    void shouldFilterAndPageTheMatches() {
        String word = word();
        UUID category = asOwner(() -> catalog.createCategory(new CreateCategoryCommand(null, "KB " + word, null, 1)))
                .id();
        categoryIds.add(category);
        UUID tag = asOwner(() -> catalog.createTag(new CreateTagCommand(word, null))).id();
        tagIds.add(tag);
        UUID plain = solution(word).id();
        UUID classified = create(new ArticleFields("Classified", null, null, null, null, null, null, word, null,
                category, List.of(tag), null)).id();
        ArticleView draft = solution(word);
        UUID published = asOwner(() -> articles.publish(new ChangeArticleStatusCommand(draft.id(), draft.version())))
                .id();
        ArticleView old = solution(word);
        UUID archived = asOwner(() -> articles.archive(new ChangeArticleStatusCommand(old.id(), old.version()))).id();

        assertThat(found(word)).containsExactlyInAnyOrder(plain, classified, published);
        assertThat(ids(search(new ArticleSearchQuery(word, Set.of("ARCHIVED"), null, null), PageRequest.of(0, 10))))
                .containsExactly(archived);
        assertThat(ids(search(new ArticleSearchQuery(word, Set.of("PUBLISHED"), null, null), PageRequest.of(0, 10))))
                .containsExactly(published);
        assertThat(ids(search(new ArticleSearchQuery(word, null, category, null), PageRequest.of(0, 10))))
                .containsExactly(classified);
        Page<ArticleSummaryView> tagged = search(new ArticleSearchQuery(null, null, null, tag), PageRequest.of(0, 10));
        assertThat(ids(tagged)).containsExactly(classified);
        assertThat(tagged.getContent().getFirst().tagIds()).containsExactly(tag);

        Page<ArticleSummaryView> first = search(ArticleSearchQuery.text(word), PageRequest.of(0, 2));
        Page<ArticleSummaryView> second = search(ArticleSearchQuery.text(word), PageRequest.of(1, 2));
        Page<ArticleSummaryView> beyond = search(ArticleSearchQuery.text(word), PageRequest.of(5, 2));
        assertThat(first.getTotalElements()).isEqualTo(3);
        assertThat(first.getContent()).hasSize(2);
        assertThat(second.getContent()).hasSize(1);
        assertThat(ids(first)).doesNotContainAnyElementsOf(ids(second));
        assertThat(beyond.getContent()).isEmpty();
        assertThat(beyond.getTotalElements()).isEqualTo(3);
    }

    // ---------------------------------------------------------------- AC-2: create from ticket

    @Test
    void shouldFillAnArticleInFromAResolvedTicketAndFindIt() {
        String cause = word();
        String fix = word();
        TicketView ticket = register();
        asOwner(() -> investigations.record(new RecordInvestigationCommand(ticket.id(), new InvestigationFields(
                "First look", "Old symptoms", null, null, "Old cause", "Old steps"))));
        asOwner(() -> investigations.record(new RecordInvestigationCommand(ticket.id(), new InvestigationFields(
                "Second look", "Drops hourly", null, null, "Certificate " + cause, "Read the log"))));
        asOwner(() -> tickets.changeStatus(new ChangeTicketStatusCommand(ticket.id(), ticket.version(),
                TicketStatus.RESOLVED, "Renewed it " + fix, null)));

        ArticleView article = asOwner(() -> articles.createFromTicket(new CreateArticleFromTicketCommand(
                ticket.id())));
        articleIds.add(article.id());

        assertThat(article.status()).isEqualTo("DRAFT");
        assertThat(article.title()).isEqualTo(ticket.subject());
        assertThat(article.problem()).isEqualTo("The VPN drops\n\nError 809");
        assertThat(article.symptoms()).isEqualTo("Drops hourly");
        assertThat(article.rootCause()).isEqualTo("Certificate " + cause);
        assertThat(article.troubleshootingSteps()).isEqualTo("Read the log");
        assertThat(article.solution()).isEqualTo("Renewed it " + fix);
        assertThat(article.sourceTicketId()).isEqualTo(ticket.id());
        assertThat(article.relatedTickets()).extracting(RelatedTicketView::id).containsExactly(ticket.id());
        assertThat(found(cause + " " + fix)).containsExactly(article.id());
    }

    // ---------------------------------------------------------------- helpers

    ArticleView solution(String solution) {
        return create(fields("Printer", solution));
    }

    static ArticleFields fields(String title, String solution) {
        return new ArticleFields(title, null, null, null, null, null, null, solution, null, null, null, null);
    }

    ArticleView create(ArticleFields fields) {
        ArticleView article = asOwner(() -> articles.create(new CreateArticleCommand(fields)));
        articleIds.add(article.id());
        return article;
    }

    List<UUID> found(String text) {
        return ids(search(ArticleSearchQuery.text(text), PageRequest.of(0, 20)));
    }

    private Page<ArticleSummaryView> search(ArticleSearchQuery query, PageRequest page) {
        return queries.search(query, page);
    }

    private static List<UUID> ids(Page<ArticleSummaryView> page) {
        return page.getContent().stream().map(ArticleSummaryView::id).toList();
    }

    private TicketView register() {
        TicketView ticket = asOwner(() -> tickets.register(new RegisterTicketCommand("EV-KB-" + word().substring(0, 8),
                "VPN drops", "P5", Instant.now().minusSeconds(600).truncatedTo(ChronoUnit.MICROS), "The VPN drops",
                "Error 809", null, null, null, null, null, null)));
        ticketIds.add(ticket.id());
        return ticket;
    }

    /** Letters only: one token for both vendors, and in no other row. */
    static String word() {
        StringBuilder word = new StringBuilder("zq");
        UUID.randomUUID().toString().chars().filter(Character::isLetterOrDigit).limit(14)
                .forEach(c -> word.append((char) ('a' + Character.digit(c, 16))));
        return word.toString();
    }

    private static <T> T asOwner(Supplier<T> action) {
        Jwt jwt = Jwt.withTokenValue("test-token").header("alg", "ES256").subject("knowledge-owner").build();
        SecurityContextHolder.getContext().setAuthentication(
                new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority("ROLE_OWNER"))));
        try {
            return action.get();
        } finally {
            SecurityContextHolder.clearContext();
        }
    }
}
