package com.itsupport.commandcenter.ticket.application;

/**
 * Proposed values extracted from pasted text by fixed local rules; every field may be null when the
 * pattern was not found. The user reviews and corrects them before saving (TASK-054 AC-1, AC-2).
 */
public record TextExtractionResult(
        String easyVistaReference,
        String requesterName,
        String affectedApplication,
        String errorMessage,
        String reportedSteps) {
}
