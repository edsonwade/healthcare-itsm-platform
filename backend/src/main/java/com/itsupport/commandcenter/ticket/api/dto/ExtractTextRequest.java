package com.itsupport.commandcenter.ticket.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** The raw text to extract proposed ticket values from (TASK-054). */
public record ExtractTextRequest(
        @NotBlank @Size(max = TicketRequestLimits.TEXT_MAX) String text) {
}
