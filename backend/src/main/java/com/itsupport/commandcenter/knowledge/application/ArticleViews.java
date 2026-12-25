package com.itsupport.commandcenter.knowledge.application;

import com.itsupport.commandcenter.knowledge.application.port.ArticleSearchPort.ArticleRow;
import com.itsupport.commandcenter.knowledge.domain.KnowledgeArticle;
import com.itsupport.commandcenter.ticket.application.TicketView;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Read models of the knowledge module (no entity leaves the module). */
public final class ArticleViews {

    private ArticleViews() {
    }

    /** A ticket related to an article, with what a link to it shows. */
    public record RelatedTicketView(UUID id, String easyVistaReference, String subject, String status) {
    }

    /**
     * One article with its whole text.
     *
     * @param status         an {@code ArticleStatus} name
     * @param sourceTicketId the ticket it was created from, {@code null} for none
     * @param relatedTickets the source ticket included, ordered by reference
     */
    public record ArticleView(UUID id, String title, String summary, String problem, String symptoms,
            String rootCause, String technicalEnvironment, String troubleshootingSteps, String solution,
            String workaround, UUID categoryId, UUID sourceTicketId, String status, Instant publishedAt,
            List<UUID> tagIds, List<RelatedTicketView> relatedTickets, Instant createdAt, String createdBy,
            Instant updatedAt, String updatedBy, long version) {
    }

    /** One article in a list. */
    public record ArticleSummaryView(UUID id, String title, String summary, UUID categoryId, UUID sourceTicketId,
            String status, Instant publishedAt, List<UUID> tagIds, Instant createdAt, Instant updatedAt,
            String updatedBy, long version) {
    }

    static RelatedTicketView related(TicketView ticket) {
        return new RelatedTicketView(ticket.id(), ticket.easyVistaReference(), ticket.subject(), ticket.status());
    }

    static ArticleView article(KnowledgeArticle article, List<UUID> tagIds, List<RelatedTicketView> relatedTickets) {
        return new ArticleView(article.getId(), article.getTitle(), article.getSummary(), article.getProblem(),
                article.getSymptoms(), article.getRootCause(), article.getTechnicalEnvironment(),
                article.getTroubleshootingSteps(), article.getSolution(), article.getWorkaround(),
                article.getCategoryId(), article.getSourceTicketId(), article.getStatus().name(),
                article.getPublishedAt(), tagIds, relatedTickets, article.getCreatedAt(), article.getCreatedBy(),
                article.getUpdatedAt(), article.getUpdatedBy(), article.getVersion());
    }

    static ArticleSummaryView summary(ArticleRow row, List<UUID> tagIds) {
        return new ArticleSummaryView(row.id(), row.title(), row.summary(), row.categoryId(), row.sourceTicketId(),
                row.status(), row.publishedAt(), tagIds, row.createdAt(), row.updatedAt(), row.updatedBy(),
                row.version());
    }
}
