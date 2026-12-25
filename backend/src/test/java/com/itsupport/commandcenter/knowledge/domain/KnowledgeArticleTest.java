package com.itsupport.commandcenter.knowledge.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.itsupport.commandcenter.shared.error.ConflictException;
import com.itsupport.commandcenter.shared.error.DomainRuleViolationException;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class KnowledgeArticleTest {

    private static final Instant NOW = Instant.parse("2026-12-25T10:00:00Z");

    @Test
    void shouldStartAsADraftWithStrippedTextAndBlanksAsNull() {
        UUID category = UUID.randomUUID();
        UUID ticket = UUID.randomUUID();

        KnowledgeArticle article = KnowledgeArticle.draft(UUID.randomUUID(), ticket, new ArticleText("  VPN drops ",
                "Summary", "Problem", "Symptoms", "Cause", "Windows 11", "Steps", " Solution\n", "  "), category);

        assertThat(article.getStatus()).isEqualTo(ArticleStatus.DRAFT);
        assertThat(article.getPublishedAt()).isNull();
        assertThat(article.getSourceTicketId()).isEqualTo(ticket);
        assertThat(article.getCategoryId()).isEqualTo(category);
        assertThat(article.getTitle()).isEqualTo("VPN drops");
        assertThat(article.getSummary()).isEqualTo("Summary");
        assertThat(article.getProblem()).isEqualTo("Problem");
        assertThat(article.getSymptoms()).isEqualTo("Symptoms");
        assertThat(article.getRootCause()).isEqualTo("Cause");
        assertThat(article.getTechnicalEnvironment()).isEqualTo("Windows 11");
        assertThat(article.getTroubleshootingSteps()).isEqualTo("Steps");
        assertThat(article.getSolution()).isEqualTo("Solution");
        assertThat(article.getWorkaround()).isNull();
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   "})
    void shouldRequireATitle(String title) {
        assertThatThrownBy(() -> draft(title)).isInstanceOf(DomainRuleViolationException.class)
                .hasMessageContaining("title");
    }

    @Test
    void shouldRefuseTextOverTheLimit() {
        KnowledgeArticle article = draft("VPN");
        String tooLong = "x".repeat(KnowledgeArticle.TEXT_MAX + 1);

        assertThatThrownBy(() -> draft("x".repeat(KnowledgeArticle.TITLE_MAX + 1)))
                .isInstanceOf(DomainRuleViolationException.class);
        assertThatThrownBy(() -> article.revise(new ArticleText("VPN", null, null, null, null, null, null, tooLong,
                null), null)).isInstanceOf(DomainRuleViolationException.class).hasMessageContaining("solution");
    }

    @Test
    void shouldPublishOnlyADraft() {
        KnowledgeArticle article = draft("VPN");

        article.publish(NOW);

        assertThat(article.getStatus()).isEqualTo(ArticleStatus.PUBLISHED);
        assertThat(article.getPublishedAt()).isEqualTo(NOW);
        assertThatThrownBy(() -> article.publish(NOW.plusSeconds(1))).isInstanceOf(ConflictException.class);
        assertThat(article.getPublishedAt()).isEqualTo(NOW);
    }

    @Test
    void shouldFreezeWhileArchivedAndReturnToTheStatusItHad() {
        KnowledgeArticle article = draft("VPN");
        assertThatThrownBy(article::unarchive).isInstanceOf(ConflictException.class);

        article.archive();
        assertThat(article.getStatus()).isEqualTo(ArticleStatus.ARCHIVED);
        assertThatThrownBy(article::archive).isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> article.publish(NOW)).isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> article.revise(title("Other"), null)).isInstanceOf(ConflictException.class);
        article.unarchive();
        assertThat(article.getStatus()).isEqualTo(ArticleStatus.DRAFT);

        article.publish(NOW);
        article.archive();
        article.unarchive();
        assertThat(article.getStatus()).isEqualTo(ArticleStatus.PUBLISHED);
        assertThat(article.getPublishedAt()).isEqualTo(NOW);
    }

    private static KnowledgeArticle draft(String title) {
        return KnowledgeArticle.draft(UUID.randomUUID(), null, title(title), null);
    }

    private static ArticleText title(String title) {
        return new ArticleText(title, null, null, null, null, null, null, null, null);
    }
}
