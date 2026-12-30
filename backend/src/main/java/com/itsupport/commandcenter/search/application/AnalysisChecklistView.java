package com.itsupport.commandcenter.search.application;

import java.util.List;

/**
 * A short summary of the reported problem and a list of things to check, built from the ticket's
 * own data and from similar resolved tickets and knowledge articles (TASK-055). Informational only:
 * nothing is changed and no outside service is called (AC-3, AC-4).
 */
public record AnalysisChecklistView(String problemSummary, List<CheckItem> items) {

    /**
     * One thing to check or consider.
     *
     * @param text       what to check, in plain language
     * @param sourceType TICKET, ARTICLE or SELF (the ticket itself)
     * @param sourceId   the id of the ticket or article, or null for SELF
     * @param sourceLabel a human-readable label (reference or title)
     */
    public record CheckItem(String text, String sourceType, String sourceId, String sourceLabel) {
    }
}
