package com.itsupport.commandcenter.search.api.dto;

import com.itsupport.commandcenter.search.application.AnalysisChecklistView;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/**
 * Problem summary and analysis checklist (TASK-055). Every check item shows where it comes from
 * (AC-1); when nothing similar exists, one item says so (AC-2). Informational only (AC-3).
 */
public record AnalysisChecklistResponse(
        @Schema(description = "One-line summary built from the ticket's own fields") String problemSummary,
        @Schema(description = "Things to check, each with a source") List<CheckItemResponse> items) {

    @Schema(name = "AnalysisCheckItem")
    public record CheckItemResponse(
            String text,
            @Schema(allowableValues = {"TICKET", "ARTICLE", "SELF"}) String sourceType,
            @Schema(description = "Id of the ticket or article, null for SELF", nullable = true) String sourceId,
            @Schema(description = "Human-readable label: reference or title") String sourceLabel) {
    }

    public static AnalysisChecklistResponse from(AnalysisChecklistView view) {
        return new AnalysisChecklistResponse(view.problemSummary(),
                view.items().stream()
                        .map(item -> new CheckItemResponse(item.text(), item.sourceType(), item.sourceId(),
                                item.sourceLabel()))
                        .toList());
    }
}
