package com.itsupport.commandcenter.knowledge.application;

import com.itsupport.commandcenter.knowledge.application.port.TicketInvestigationPort.InvestigationNotes;
import com.itsupport.commandcenter.knowledge.domain.ArticleText;
import com.itsupport.commandcenter.knowledge.domain.KnowledgeArticle;
import com.itsupport.commandcenter.resolution.application.ResolutionViews.ResolutionView;
import com.itsupport.commandcenter.ticket.application.TicketView;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The text a new article takes from a resolved ticket (Doc §3.13). The resolution in force comes
 * first; the latest investigation fills what the resolution leaves empty. A resolution always has a
 * summary, so the solution is never empty: without a solution text it is that summary. The technical
 * environment and the workaround are recorded nowhere on a ticket and stay for the author.
 */
final class TicketArticleText {

    private static final String CUT = "…";

    private TicketArticleText() {
    }

    /** {@code notes} is the latest investigation, {@code null} for none. */
    static ArticleText from(TicketView ticket, ResolutionView resolution, InvestigationNotes notes) {
        InvestigationNotes known = notes == null ? new InvestigationNotes(null, null, null, null) : notes;
        return new ArticleText(ticket.subject(),
                shorten(resolution.summary(), KnowledgeArticle.SUMMARY_MAX),
                shorten(joined(ticket.description(), ticket.errorMessage()), KnowledgeArticle.TEXT_MAX),
                known.symptoms(),
                firstText(resolution.rootCause(), known.rootCause()),
                null,
                firstText(known.actionsTaken(), known.findings()),
                firstText(resolution.solution(), resolution.summary()),
                null);
    }

    private static String firstText(String preferred, String fallback) {
        return hasText(preferred) ? preferred : fallback;
    }

    private static String joined(String first, String second) {
        String text = Stream.of(first, second).filter(TicketArticleText::hasText).collect(Collectors.joining("\n\n"));
        return text.isEmpty() ? null : text;
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    /** The source text may be longer than the article field; the ticket keeps the whole text. */
    private static String shorten(String value, int max) {
        if (Objects.requireNonNullElse(value, "").length() <= max) {
            return value;
        }
        int end = max - CUT.length();
        if (Character.isHighSurrogate(value.charAt(end - 1))) {
            end--;
        }
        return value.substring(0, end) + CUT;
    }
}
