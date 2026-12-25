package com.itsupport.commandcenter.knowledge.domain;

/** Life of a knowledge article; articles are archived, never deleted. */
public enum ArticleStatus {
    DRAFT,
    PUBLISHED,
    ARCHIVED
}
