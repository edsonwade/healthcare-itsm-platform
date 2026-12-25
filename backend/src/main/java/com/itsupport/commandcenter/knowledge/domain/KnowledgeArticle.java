package com.itsupport.commandcenter.knowledge.domain;

import com.itsupport.commandcenter.shared.error.ConflictException;
import com.itsupport.commandcenter.shared.error.DomainRuleViolationException;
import com.itsupport.commandcenter.shared.persistence.AuditedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * A knowledge article ({@code knowledge_articles}, Doc §3.13), written from a ticket or on its own.
 * It starts as a draft; {@code publishedAt} keeps the first publication. An archived article does
 * not change until it is restored.
 *
 * <p>Never add {@code @DynamicUpdate}: on Oracle the full-text index is refreshed only when the
 * statement sets {@code title}, the column it is declared on, so every update must write all columns.
 */
@Entity
@Table(name = "knowledge_articles")
public class KnowledgeArticle extends AuditedEntity {

    public static final int TITLE_MAX = 255;
    public static final int SUMMARY_MAX = 1_000;
    public static final int TEXT_MAX = 20_000;

    @Column(name = "title", nullable = false, length = TITLE_MAX)
    private String title;

    @Column(name = "summary", length = SUMMARY_MAX)
    private String summary;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "problem")
    private String problem;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "symptoms")
    private String symptoms;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "root_cause")
    private String rootCause;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "technical_environment")
    private String technicalEnvironment;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "troubleshooting_steps")
    private String troubleshootingSteps;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "solution")
    private String solution;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "workaround")
    private String workaround;

    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "category_id")
    private UUID categoryId;

    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "source_ticket_id", updatable = false)
    private UUID sourceTicketId;

    @Enumerated(EnumType.STRING)
    @Column(name = "article_status", nullable = false, length = 30)
    private ArticleStatus status;

    @Column(name = "published_at")
    private Instant publishedAt;

    /** For JPA only. */
    protected KnowledgeArticle() {
    }

    private KnowledgeArticle(UUID id, UUID sourceTicketId) {
        super(id);
        this.sourceTicketId = sourceTicketId;
        this.status = ArticleStatus.DRAFT;
    }

    /** A new draft; {@code sourceTicketId} is the ticket it was created from, {@code null} for none. */
    public static KnowledgeArticle draft(UUID id, UUID sourceTicketId, ArticleText text, UUID categoryId) {
        KnowledgeArticle article = new KnowledgeArticle(id, sourceTicketId);
        article.revise(text, categoryId);
        return article;
    }

    /**
     * Replaces the text and the category.
     *
     * @throws ConflictException when the article is archived
     * @throws DomainRuleViolationException when the title is missing or a field is too long
     */
    public void revise(ArticleText text, UUID newCategoryId) {
        requireNotArchived();
        Objects.requireNonNull(text, "text");
        String requiredTitle = optionalText(text.title(), TITLE_MAX, "title");
        if (requiredTitle == null) {
            throw new DomainRuleViolationException("The title is required.");
        }
        this.title = requiredTitle;
        this.summary = optionalText(text.summary(), SUMMARY_MAX, "summary");
        this.problem = optionalText(text.problem(), TEXT_MAX, "problem");
        this.symptoms = optionalText(text.symptoms(), TEXT_MAX, "symptoms");
        this.rootCause = optionalText(text.rootCause(), TEXT_MAX, "root cause");
        this.technicalEnvironment = optionalText(text.technicalEnvironment(), TEXT_MAX, "technical environment");
        this.troubleshootingSteps = optionalText(text.troubleshootingSteps(), TEXT_MAX, "troubleshooting steps");
        this.solution = optionalText(text.solution(), TEXT_MAX, "solution");
        this.workaround = optionalText(text.workaround(), TEXT_MAX, "workaround");
        this.categoryId = newCategoryId;
    }

    /** @throws ConflictException when the article is not a draft */
    public void publish(Instant at) {
        Objects.requireNonNull(at, "at");
        if (status != ArticleStatus.DRAFT) {
            throw new ConflictException("Only a draft can be published; the article is " + status + ".");
        }
        status = ArticleStatus.PUBLISHED;
        publishedAt = at;
    }

    /** @throws ConflictException when the article is already archived */
    public void archive() {
        requireNotArchived();
        status = ArticleStatus.ARCHIVED;
    }

    /**
     * Restores an archived article: published again if it had been published, a draft otherwise.
     *
     * @throws ConflictException when the article is not archived
     */
    public void unarchive() {
        if (status != ArticleStatus.ARCHIVED) {
            throw new ConflictException("The article is not archived.");
        }
        status = publishedAt == null ? ArticleStatus.DRAFT : ArticleStatus.PUBLISHED;
    }

    private void requireNotArchived() {
        if (status == ArticleStatus.ARCHIVED) {
            throw new ConflictException("The article is archived; unarchive it first.");
        }
    }

    /** Oracle stores '' as NULL: blank optional text is normalized to null on both vendors. */
    private static String optionalText(String value, int max, String field) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String stripped = value.strip();
        if (stripped.length() > max) {
            throw new DomainRuleViolationException("The " + field + " must have at most " + max + " characters.");
        }
        return stripped;
    }

    public String getTitle() {
        return title;
    }

    public String getSummary() {
        return summary;
    }

    public String getProblem() {
        return problem;
    }

    public String getSymptoms() {
        return symptoms;
    }

    public String getRootCause() {
        return rootCause;
    }

    public String getTechnicalEnvironment() {
        return technicalEnvironment;
    }

    public String getTroubleshootingSteps() {
        return troubleshootingSteps;
    }

    public String getSolution() {
        return solution;
    }

    public String getWorkaround() {
        return workaround;
    }

    public UUID getCategoryId() {
        return categoryId;
    }

    public UUID getSourceTicketId() {
        return sourceTicketId;
    }

    public ArticleStatus getStatus() {
        return status;
    }

    public Instant getPublishedAt() {
        return publishedAt;
    }
}
