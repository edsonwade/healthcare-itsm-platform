package com.itsupport.commandcenter.ticket.api.dto;

import jakarta.validation.constraints.Size;

/** Confirmed photo metadata: application, screen and the text the user reviewed (TASK-056). */
public record UpdateAttachmentMetadataRequest(
        @Size(max = 255) String affectedApplication,
        @Size(max = 255) String screenLabel,
        @Size(max = 50_000) String extractedText) {
}
