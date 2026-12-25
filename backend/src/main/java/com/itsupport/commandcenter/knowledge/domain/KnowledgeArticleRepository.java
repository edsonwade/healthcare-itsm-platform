package com.itsupport.commandcenter.knowledge.domain;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

/** Articles are archived, never deleted: the repository offers no delete. */
public interface KnowledgeArticleRepository extends Repository<KnowledgeArticle, UUID> {

    KnowledgeArticle saveAndFlush(KnowledgeArticle article);

    void flush();

    Optional<KnowledgeArticle> findById(UUID id);
}
