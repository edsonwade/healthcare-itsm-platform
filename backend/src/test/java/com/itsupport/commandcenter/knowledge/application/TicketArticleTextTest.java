package com.itsupport.commandcenter.knowledge.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.itsupport.commandcenter.knowledge.application.port.TicketInvestigationPort.InvestigationNotes;
import com.itsupport.commandcenter.knowledge.domain.ArticleText;
import com.itsupport.commandcenter.knowledge.domain.KnowledgeArticle;
import com.itsupport.commandcenter.resolution.application.ResolutionViews.ResolutionView;
import com.itsupport.commandcenter.ticket.application.TicketView;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class TicketArticleTextTest {

    private static final Instant NOW = Instant.parse("2026-12-25T10:00:00Z");

    @Test
    void shouldPreferTheResolutionOverTheInvestigation() {
        ArticleText text = TicketArticleText.from(ticket("The VPN drops", "Error 809"),
                resolution("Fixed the VPN", "Expired certificate", "Renewed the certificate"),
                new InvestigationNotes("Drops hourly", "Saw 809 in the log", "Maybe the router", "Checked the router"));

        assertThat(text).isEqualTo(new ArticleText("VPN", "Fixed the VPN", "The VPN drops\n\nError 809",
                "Drops hourly", "Expired certificate", null, "Checked the router", "Renewed the certificate", null));
    }

    @Test
    void shouldFallBackToTheInvestigationAndTheResolutionSummary() {
        ArticleText text = TicketArticleText.from(ticket(null, "Error 809"), resolution("Fixed the VPN", null, null),
                new InvestigationNotes(null, "Saw 809 in the log", "Expired certificate", null));

        assertThat(text.problem()).isEqualTo("Error 809");
        assertThat(text.rootCause()).isEqualTo("Expired certificate");
        assertThat(text.troubleshootingSteps()).isEqualTo("Saw 809 in the log");
        assertThat(text.solution()).isEqualTo("Fixed the VPN");
    }

    @Test
    void shouldWorkWithoutAnInvestigationOrTicketText() {
        ArticleText text = TicketArticleText.from(ticket(null, null), resolution("Fixed the VPN", null, null), null);

        assertThat(text).isEqualTo(new ArticleText("VPN", "Fixed the VPN", null, null, null, null, null,
                "Fixed the VPN", null));
    }

    @Test
    void shouldShortenTextThatDoesNotFitTheArticle() {
        String half = "x".repeat(KnowledgeArticle.TEXT_MAX);
        // The emoji (two chars) sits across the cut and must not be split.
        String summary = "s".repeat(KnowledgeArticle.SUMMARY_MAX - 2) + "\uD83D\uDE00" + "tail";

        ArticleText text = TicketArticleText.from(ticket(half, half), resolution(summary, null, null), null);

        assertThat(text.problem()).hasSize(KnowledgeArticle.TEXT_MAX).endsWith("…");
        assertThat(text.summary()).isEqualTo("s".repeat(KnowledgeArticle.SUMMARY_MAX - 2) + "…");
        assertThat(text.solution()).isEqualTo(summary);
    }

    private static TicketView ticket(String description, String errorMessage) {
        return new TicketView(UUID.randomUUID(), "EV-1", "VPN", description, errorMessage, null, null, null, "P3",
                "RESOLVED", List.of(), null, NOW, null, null, NOW, null, null, List.of(), false, NOW, "test", NOW,
                "test", 1, null, null, null);
    }

    private static ResolutionView resolution(String summary, String rootCause, String solution) {
        return new ResolutionView(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), null, null, null, true,
                NOW, "test", summary, rootCause, solution, 60, null, "NOT_CONFIGURED", NOW, "test");
    }
}
