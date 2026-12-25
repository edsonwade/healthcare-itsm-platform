package com.itsupport.commandcenter.knowledge.api.dto;

import com.itsupport.commandcenter.knowledge.application.ArticleViews.ArticleSummaryView;
import com.itsupport.commandcenter.knowledge.application.ArticleViews.ArticleView;
import com.itsupport.commandcenter.knowledge.application.ArticleViews.RelatedTicketView;
import com.itsupport.commandcenter.knowledge.application.command.ArticleCommands.ArticleFields;
import com.itsupport.commandcenter.knowledge.application.command.ArticleCommands.ChangeArticleStatusCommand;
import com.itsupport.commandcenter.knowledge.application.command.ArticleCommands.CreateArticleCommand;
import com.itsupport.commandcenter.knowledge.application.command.ArticleCommands.UpdateArticleCommand;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Request and response bodies of the knowledge module. */
public final class ArticleDtos {

    /** Article statuses, as a pattern. */
    public static final String STATUSES = "DRAFT|PUBLISHED|ARCHIVED";

    static final int TITLE_MAX = 255;
    static final int SUMMARY_MAX = 1_000;
    static final int TEXT_MAX = 20_000;
    static final int TAGS_MAX = 20;
    static final int TICKETS_MAX = 20;

    private ArticleDtos() {
    }

    @Schema(description = "A new draft; only the title is required")
    public record CreateArticleRequest(
            @NotBlank @Size(max = TITLE_MAX) String title,
            @Size(max = SUMMARY_MAX) String summary,
            @Size(max = TEXT_MAX) String problem,
            @Size(max = TEXT_MAX) String symptoms,
            @Size(max = TEXT_MAX) String rootCause,
            @Size(max = TEXT_MAX) String technicalEnvironment,
            @Size(max = TEXT_MAX) String troubleshootingSteps,
            @Size(max = TEXT_MAX) String solution,
            @Size(max = TEXT_MAX) String workaround,
            @Schema(description = "A top-level category") UUID categoryId,
            @Size(max = TAGS_MAX) List<@NotNull UUID> tagIds,
            @Size(max = TICKETS_MAX) List<@NotNull UUID> relatedTicketIds) {

        public CreateArticleCommand toCommand() {
            return new CreateArticleCommand(new ArticleFields(title, summary, problem, symptoms, rootCause,
                    technicalEnvironment, troubleshootingSteps, solution, workaround, categoryId, tagIds,
                    relatedTicketIds));
        }
    }

    @Schema(description = "Full replacement of the content, with the version last read. The source ticket stays "
            + "related even when relatedTicketIds leaves it out")
    public record UpdateArticleRequest(
            @NotBlank @Size(max = TITLE_MAX) String title,
            @Size(max = SUMMARY_MAX) String summary,
            @Size(max = TEXT_MAX) String problem,
            @Size(max = TEXT_MAX) String symptoms,
            @Size(max = TEXT_MAX) String rootCause,
            @Size(max = TEXT_MAX) String technicalEnvironment,
            @Size(max = TEXT_MAX) String troubleshootingSteps,
            @Size(max = TEXT_MAX) String solution,
            @Size(max = TEXT_MAX) String workaround,
            @Schema(description = "A top-level category") UUID categoryId,
            @Size(max = TAGS_MAX) List<@NotNull UUID> tagIds,
            @Size(max = TICKETS_MAX) List<@NotNull UUID> relatedTicketIds,
            @NotNull @PositiveOrZero Long version) {

        public UpdateArticleCommand toCommand(UUID articleId) {
            return new UpdateArticleCommand(articleId, version, new ArticleFields(title, summary, problem, symptoms,
                    rootCause, technicalEnvironment, troubleshootingSteps, solution, workaround, categoryId, tagIds,
                    relatedTicketIds));
        }
    }

    @Schema(description = "The version last read")
    public record ArticleVersionRequest(@NotNull @PositiveOrZero Long version) {

        public ChangeArticleStatusCommand toCommand(UUID articleId) {
            return new ChangeArticleStatusCommand(articleId, version);
        }
    }

    public record RelatedTicketResponse(UUID id, String easyVistaReference, String subject, String status) {

        static RelatedTicketResponse from(RelatedTicketView view) {
            return new RelatedTicketResponse(view.id(), view.easyVistaReference(), view.subject(), view.status());
        }
    }

    @Schema(description = "An article. sourceTicketId is the ticket it was created from (null for none), also "
            + "listed in relatedTickets; publishedAt is the first publication")
    public record ArticleResponse(UUID id, String title, String summary, String problem, String symptoms,
            String rootCause, String technicalEnvironment, String troubleshootingSteps, String solution,
            String workaround, UUID categoryId, UUID sourceTicketId,
            @Schema(allowableValues = {"DRAFT", "PUBLISHED", "ARCHIVED"}) String status, Instant publishedAt,
            List<UUID> tagIds, List<RelatedTicketResponse> relatedTickets, Instant createdAt, String createdBy,
            Instant updatedAt, String updatedBy, long version) {

        public static ArticleResponse from(ArticleView view) {
            return new ArticleResponse(view.id(), view.title(), view.summary(), view.problem(), view.symptoms(),
                    view.rootCause(), view.technicalEnvironment(), view.troubleshootingSteps(), view.solution(),
                    view.workaround(), view.categoryId(), view.sourceTicketId(), view.status(), view.publishedAt(),
                    view.tagIds(), view.relatedTickets().stream().map(RelatedTicketResponse::from).toList(),
                    view.createdAt(), view.createdBy(), view.updatedAt(), view.updatedBy(), view.version());
        }
    }

    @Schema(description = "An article in a list, without its long text")
    public record ArticleSummaryResponse(UUID id, String title, String summary, UUID categoryId, UUID sourceTicketId,
            @Schema(allowableValues = {"DRAFT", "PUBLISHED", "ARCHIVED"}) String status, Instant publishedAt,
            List<UUID> tagIds, Instant createdAt, Instant updatedAt, String updatedBy, long version) {

        public static ArticleSummaryResponse from(ArticleSummaryView view) {
            return new ArticleSummaryResponse(view.id(), view.title(), view.summary(), view.categoryId(),
                    view.sourceTicketId(), view.status(), view.publishedAt(), view.tagIds(), view.createdAt(),
                    view.updatedAt(), view.updatedBy(), view.version());
        }
    }
}
