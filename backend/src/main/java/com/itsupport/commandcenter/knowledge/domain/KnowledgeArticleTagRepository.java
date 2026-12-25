package com.itsupport.commandcenter.knowledge.domain;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface KnowledgeArticleTagRepository extends Repository<KnowledgeArticleTag, KnowledgeArticleTag.Key> {

    KnowledgeArticleTag save(KnowledgeArticleTag tag);

    void delete(KnowledgeArticleTag tag);

    List<KnowledgeArticleTag> findAllByIdArticleId(UUID articleId);

    List<KnowledgeArticleTag> findAllByIdArticleIdIn(Collection<UUID> articleIds);
}
