package com.itsupport.commandcenter.knowledge.application;

import com.itsupport.commandcenter.knowledge.application.ArticleViews.ArticleSummaryView;
import com.itsupport.commandcenter.knowledge.application.ArticleViews.ArticleView;
import com.itsupport.commandcenter.knowledge.application.ArticleViews.RelatedTicketView;
import com.itsupport.commandcenter.knowledge.application.port.ArticleSearchPort;
import com.itsupport.commandcenter.knowledge.application.port.ArticleSearchPort.ArticleRow;
import com.itsupport.commandcenter.knowledge.application.query.ArticleSearchQuery;
import com.itsupport.commandcenter.knowledge.domain.KnowledgeArticle;
import com.itsupport.commandcenter.knowledge.domain.KnowledgeArticleRepository;
import com.itsupport.commandcenter.knowledge.domain.KnowledgeArticleTag;
import com.itsupport.commandcenter.knowledge.domain.KnowledgeArticleTagRepository;
import com.itsupport.commandcenter.knowledge.domain.KnowledgeArticleTicketRepository;
import com.itsupport.commandcenter.shared.error.NotFoundException;
import com.itsupport.commandcenter.ticket.application.TicketQueryService;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Reads of knowledge articles: one article, and the list with full-text search. Every signed-in role reads. */
@Service
@Transactional(readOnly = true)
public class KnowledgeQueryService {

    private final KnowledgeArticleRepository articles;
    private final KnowledgeArticleTagRepository articleTags;
    private final KnowledgeArticleTicketRepository articleTickets;
    private final ArticleSearchPort search;
    private final TicketQueryService tickets;

    public KnowledgeQueryService(KnowledgeArticleRepository articles, KnowledgeArticleTagRepository articleTags,
            KnowledgeArticleTicketRepository articleTickets, ArticleSearchPort search, TicketQueryService tickets) {
        this.articles = articles;
        this.articleTags = articleTags;
        this.articleTickets = articleTickets;
        this.search = search;
        this.tickets = tickets;
    }

    /** @throws NotFoundException (404) for an unknown article */
    public ArticleView article(UUID id) {
        return view(articles.findById(id).orElseThrow(() -> NotFoundException.of("Article", id)));
    }

    /** One page of articles; see {@link ArticleSearchPort#search} for the default order. */
    public Page<ArticleSummaryView> search(ArticleSearchQuery query, Pageable pageable) {
        Page<ArticleRow> page = search.search(query, pageable);
        Map<UUID, List<UUID>> tagIds = page.isEmpty() ? Map.of()
                : articleTags.findAllByIdArticleIdIn(page.getContent().stream().map(ArticleRow::id).toList()).stream()
                        .collect(Collectors.groupingBy(KnowledgeArticleTag::getArticleId,
                                Collectors.mapping(KnowledgeArticleTag::getTagId, Collectors.toList())));
        return page.map(row -> ArticleViews.summary(row,
                tagIds.getOrDefault(row.id(), List.of()).stream().sorted().toList()));
    }

    private ArticleView view(KnowledgeArticle article) {
        List<UUID> tagIds = articleTags.findAllByIdArticleId(article.getId()).stream()
                .map(KnowledgeArticleTag::getTagId).sorted().toList();
        List<RelatedTicketView> related = articleTickets.findAllByIdArticleId(article.getId()).stream()
                .map(link -> ArticleViews.related(tickets.ticket(link.getTicketId())))
                .sorted(Comparator.comparing(RelatedTicketView::easyVistaReference))
                .toList();
        return ArticleViews.article(article, tagIds, related);
    }
}
