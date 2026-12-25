package com.itsupport.commandcenter.knowledge.application;

import java.time.Instant;
import java.util.UUID;

/** Published inside the publishing transaction; side reactions listen AFTER_COMMIT. */
public record KnowledgeArticlePublished(UUID articleId, String title, Instant at) {
}
