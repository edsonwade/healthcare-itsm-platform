package com.itsupport.commandcenter.knowledge.application.command;

import java.util.List;
import java.util.UUID;

/** Commands of the knowledge module. */
public final class ArticleCommands {

    private ArticleCommands() {
    }

    /**
     * The Doc §3.13 content of an article; only the title is required. {@code tagIds} and
     * {@code relatedTicketIds} may be null or empty for none.
     */
    public record ArticleFields(String title, String summary, String problem, String symptoms, String rootCause,
            String technicalEnvironment, String troubleshootingSteps, String solution, String workaround,
            UUID categoryId, List<UUID> tagIds, List<UUID> relatedTicketIds) {
    }

    /** CreateArticle: a new draft, independent of any source ticket. */
    public record CreateArticleCommand(ArticleFields fields) {
    }

    /** CreateArticleFromTicket: a new draft filled in from a resolved ticket. */
    public record CreateArticleFromTicketCommand(UUID ticketId) {
    }

    /** Replaces the content of an article; needs the version last read. */
    public record UpdateArticleCommand(UUID articleId, long expectedVersion, ArticleFields fields) {
    }

    /** Publishes, archives or restores an article; needs the version last read. */
    public record ChangeArticleStatusCommand(UUID articleId, long expectedVersion) {
    }
}
