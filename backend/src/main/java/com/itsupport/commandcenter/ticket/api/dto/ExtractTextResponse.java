package com.itsupport.commandcenter.ticket.api.dto;

import com.itsupport.commandcenter.ticket.application.TextExtractionResult;

/** Proposed values extracted from pasted text; every field may be null (TASK-054). */
public record ExtractTextResponse(
        String easyVistaReference,
        String requesterName,
        String affectedApplication,
        String errorMessage,
        String reportedSteps) {

    public static ExtractTextResponse from(TextExtractionResult result) {
        return new ExtractTextResponse(result.easyVistaReference(), result.requesterName(),
                result.affectedApplication(), result.errorMessage(), result.reportedSteps());
    }
}
