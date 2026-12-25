package com.itsupport.commandcenter.knowledge.application;

import com.itsupport.commandcenter.catalog.application.CatalogQueryService;
import com.itsupport.commandcenter.catalog.application.TagView;
import com.itsupport.commandcenter.knowledge.application.ArticleViews.ArticleView;
import com.itsupport.commandcenter.knowledge.application.command.ArticleCommands.ArticleFields;
import com.itsupport.commandcenter.knowledge.application.command.ArticleCommands.ChangeArticleStatusCommand;
import com.itsupport.commandcenter.knowledge.application.command.ArticleCommands.CreateArticleCommand;
import com.itsupport.commandcenter.knowledge.application.command.ArticleCommands.CreateArticleFromTicketCommand;
import com.itsupport.commandcenter.knowledge.application.command.ArticleCommands.UpdateArticleCommand;
import com.itsupport.commandcenter.knowledge.application.port.TicketInvestigationPort;
import com.itsupport.commandcenter.knowledge.domain.ArticleText;
import com.itsupport.commandcenter.knowledge.domain.KnowledgeArticle;
import com.itsupport.commandcenter.knowledge.domain.KnowledgeArticleRepository;
import com.itsupport.commandcenter.knowledge.domain.KnowledgeArticleTag;
import com.itsupport.commandcenter.knowledge.domain.KnowledgeArticleTagRepository;
import com.itsupport.commandcenter.knowledge.domain.KnowledgeArticleTicket;
import com.itsupport.commandcenter.knowledge.domain.KnowledgeArticleTicketRepository;
import com.itsupport.commandcenter.resolution.application.ResolutionQueryService;
import com.itsupport.commandcenter.resolution.application.ResolutionViews.CycleView;
import com.itsupport.commandcenter.resolution.application.ResolutionViews.ResolutionView;
import com.itsupport.commandcenter.shared.error.ConflictException;
import com.itsupport.commandcenter.shared.error.DomainRuleViolationException;
import com.itsupport.commandcenter.shared.error.NotFoundException;
import com.itsupport.commandcenter.shared.id.UuidGenerator;
import com.itsupport.commandcenter.ticket.application.TicketQueryService;
import com.itsupport.commandcenter.ticket.application.TicketView;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Knowledge articles (APPLICATION_ARCHITECTURE.md §4: CreateArticle, CreateArticleFromTicket).
 * OWNER and ANALYST write. A change carries the version the caller read and fails with 409 when it
 * changed. The source ticket of an article always stays among its related tickets.
 */
@Service
@Transactional
@PreAuthorize("hasAnyRole('OWNER', 'ANALYST')")
public class KnowledgeCommandService {

    private final KnowledgeArticleRepository articles;
    private final KnowledgeArticleTagRepository articleTags;
    private final KnowledgeArticleTicketRepository articleTickets;
    private final KnowledgeQueryService queries;
    private final CatalogQueryService catalog;
    private final TicketQueryService tickets;
    private final ResolutionQueryService resolutions;
    private final TicketInvestigationPort investigations;
    private final UuidGenerator ids;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    public KnowledgeCommandService(KnowledgeArticleRepository articles, KnowledgeArticleTagRepository articleTags,
            KnowledgeArticleTicketRepository articleTickets, KnowledgeQueryService queries,
            CatalogQueryService catalog, TicketQueryService tickets, ResolutionQueryService resolutions,
            TicketInvestigationPort investigations, UuidGenerator ids, Clock clock,
            ApplicationEventPublisher events) {
        this.articles = articles;
        this.articleTags = articleTags;
        this.articleTickets = articleTickets;
        this.queries = queries;
        this.catalog = catalog;
        this.tickets = tickets;
        this.resolutions = resolutions;
        this.investigations = investigations;
        this.ids = ids;
        this.clock = clock;
        this.events = events;
    }

    /**
     * Creates a draft that belongs to no source ticket.
     *
     * @throws DomainRuleViolationException (422) for an unknown category, tag or related ticket
     */
    public ArticleView create(CreateArticleCommand command) {
        ArticleFields fields = Objects.requireNonNull(command.fields(), "fields");
        catalog.requireValidClassification(fields.categoryId(), null);
        Set<UUID> tagIds = requireKnownTags(fields.tagIds());
        Set<UUID> ticketIds = requireKnownTickets(fields.relatedTicketIds());
        return saveDraft(null, text(fields), fields.categoryId(), tagIds, ticketIds);
    }

    /**
     * Creates a draft from a resolved ticket: root cause and solution of the resolution in force,
     * completed by the latest investigation ({@link TicketArticleText}), with the ticket's category
     * and tags. The ticket is the article's source and first related ticket.
     *
     * @throws NotFoundException (404) for an unknown ticket
     * @throws ConflictException (409) when the ticket is not resolved now
     */
    public ArticleView createFromTicket(CreateArticleFromTicketCommand command) {
        TicketView ticket = tickets.ticket(command.ticketId());
        ArticleText text = TicketArticleText.from(ticket, resolutionInForce(ticket.id()),
                investigations.latest(ticket.id()).orElse(null));
        return saveDraft(ticket.id(), text, ticket.categoryId(), new LinkedHashSet<>(ticket.tagIds()),
                Set.of(ticket.id()));
    }

    /**
     * Replaces the text, category, tags and related tickets. The version goes up when an article
     * field changes; tags and tickets live in their own tables, so changing only them does not.
     *
     * @throws ConflictException (409) for a stale version or an archived article
     * @throws DomainRuleViolationException (422) for an unknown category, tag or related ticket
     */
    public ArticleView update(UpdateArticleCommand command) {
        KnowledgeArticle article = load(command.articleId(), command.expectedVersion());
        ArticleFields fields = Objects.requireNonNull(command.fields(), "fields");
        catalog.requireValidClassification(fields.categoryId(), null);
        Set<UUID> tagIds = requireKnownTags(fields.tagIds());
        Set<UUID> ticketIds = requireKnownTickets(fields.relatedTicketIds());
        if (article.getSourceTicketId() != null) {
            ticketIds.add(article.getSourceTicketId());
        }
        article.revise(text(fields), fields.categoryId());
        replaceTags(article.getId(), tagIds);
        replaceTickets(article.getId(), ticketIds);
        articles.flush();
        return queries.article(article.getId());
    }

    /** @throws ConflictException (409) for a stale version or an article that is not a draft */
    public ArticleView publish(ChangeArticleStatusCommand command) {
        KnowledgeArticle article = load(command.articleId(), command.expectedVersion());
        Instant now = Instant.now(clock).truncatedTo(ChronoUnit.MICROS);
        article.publish(now);
        articles.flush();
        events.publishEvent(new KnowledgeArticlePublished(article.getId(), article.getTitle(), now));
        return queries.article(article.getId());
    }

    /** @throws ConflictException (409) for a stale version or an already archived article */
    public ArticleView archive(ChangeArticleStatusCommand command) {
        KnowledgeArticle article = load(command.articleId(), command.expectedVersion());
        article.archive();
        articles.flush();
        return queries.article(article.getId());
    }

    /** @throws ConflictException (409) for a stale version or an article that is not archived */
    public ArticleView unarchive(ChangeArticleStatusCommand command) {
        KnowledgeArticle article = load(command.articleId(), command.expectedVersion());
        article.unarchive();
        articles.flush();
        return queries.article(article.getId());
    }

    private ArticleView saveDraft(UUID sourceTicketId, ArticleText text, UUID categoryId, Set<UUID> tagIds,
            Set<UUID> ticketIds) {
        KnowledgeArticle article = articles.saveAndFlush(
                KnowledgeArticle.draft(ids.next(), sourceTicketId, text, categoryId));
        replaceTags(article.getId(), tagIds);
        replaceTickets(article.getId(), ticketIds);
        articles.flush();
        return queries.article(article.getId());
    }

    /** The current resolution of the last cycle; an open last cycle means the ticket is not resolved now. */
    private ResolutionView resolutionInForce(UUID ticketId) {
        List<CycleView> cycles = resolutions.cycles(ticketId);
        if (!cycles.isEmpty() && !cycles.getLast().open()) {
            for (ResolutionView resolution : cycles.getLast().resolutions()) {
                if (resolution.current()) {
                    return resolution;
                }
            }
        }
        throw new ConflictException("Only a resolved ticket can be turned into an article. Resolve the ticket first.");
    }

    private KnowledgeArticle load(UUID id, long expectedVersion) {
        KnowledgeArticle article = articles.findById(id).orElseThrow(() -> NotFoundException.of("Article", id));
        if (!Objects.equals(article.getVersion(), expectedVersion)) {
            throw new ConflictException("The article was changed by someone else. Reload it and try again.");
        }
        return article;
    }

    /** The distinct tag ids, each an existing catalog tag (422 otherwise). */
    private Set<UUID> requireKnownTags(List<UUID> requested) {
        Set<UUID> wanted = distinct(requested, "A tag id is missing.");
        if (!wanted.isEmpty()
                && !catalog.tags().stream().map(TagView::id).collect(Collectors.toSet()).containsAll(wanted)) {
            throw new DomainRuleViolationException("One or more tags do not exist.");
        }
        return wanted;
    }

    /** The distinct ticket ids, each an existing ticket (422 otherwise: they come in the body). */
    private Set<UUID> requireKnownTickets(List<UUID> requested) {
        Set<UUID> wanted = distinct(requested, "A related ticket id is missing.");
        try {
            wanted.forEach(tickets::ticket);
        } catch (NotFoundException unknown) {
            throw new DomainRuleViolationException("One or more related tickets do not exist.");
        }
        return wanted;
    }

    private static Set<UUID> distinct(List<UUID> requested, String missing) {
        Set<UUID> wanted = requested == null ? new LinkedHashSet<>() : new LinkedHashSet<>(requested);
        if (wanted.contains(null)) {
            throw new DomainRuleViolationException(missing);
        }
        return wanted;
    }

    private void replaceTags(UUID articleId, Set<UUID> wanted) {
        Set<UUID> kept = new HashSet<>();
        for (KnowledgeArticleTag tag : articleTags.findAllByIdArticleId(articleId)) {
            if (wanted.contains(tag.getTagId())) {
                kept.add(tag.getTagId());
            } else {
                articleTags.delete(tag);
            }
        }
        wanted.stream().filter(tagId -> !kept.contains(tagId))
                .forEach(tagId -> articleTags.save(new KnowledgeArticleTag(articleId, tagId)));
    }

    private void replaceTickets(UUID articleId, Set<UUID> wanted) {
        Set<UUID> kept = new HashSet<>();
        for (KnowledgeArticleTicket link : articleTickets.findAllByIdArticleId(articleId)) {
            if (wanted.contains(link.getTicketId())) {
                kept.add(link.getTicketId());
            } else {
                articleTickets.delete(link);
            }
        }
        wanted.stream().filter(ticketId -> !kept.contains(ticketId))
                .forEach(ticketId -> articleTickets.save(new KnowledgeArticleTicket(articleId, ticketId)));
    }

    private static ArticleText text(ArticleFields fields) {
        return new ArticleText(fields.title(), fields.summary(), fields.problem(), fields.symptoms(),
                fields.rootCause(), fields.technicalEnvironment(), fields.troubleshootingSteps(), fields.solution(),
                fields.workaround());
    }
}
