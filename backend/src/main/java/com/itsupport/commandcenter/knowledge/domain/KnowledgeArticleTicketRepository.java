package com.itsupport.commandcenter.knowledge.domain;

import java.util.List;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface KnowledgeArticleTicketRepository
        extends Repository<KnowledgeArticleTicket, KnowledgeArticleTicket.Key> {

    KnowledgeArticleTicket save(KnowledgeArticleTicket link);

    void delete(KnowledgeArticleTicket link);

    List<KnowledgeArticleTicket> findAllByIdArticleId(UUID articleId);
}
