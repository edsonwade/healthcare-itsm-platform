package com.itsupport.commandcenter.ticket.api.dto;

import com.itsupport.commandcenter.ticket.application.command.RegisterTicketCommand;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Registers a ticket. Quick registration sends only the four required fields; everything else is
 * optional.
 */
public record RegisterTicketRequest(
        @NotBlank @Size(max = 50) String easyVistaReference,
        @NotBlank @Size(max = 255) String subject,
        @NotNull @Pattern(regexp = "P[1-5]", message = "must be one of P1, P2, P3, P4, P5") String priorityCode,
        @NotNull Instant receivedAt,
        @Size(max = TicketRequestLimits.TEXT_MAX) String description,
        @Size(max = TicketRequestLimits.TEXT_MAX) String errorMessage,
        @Size(max = 150) String requesterName,
        UUID categoryId,
        UUID subcategoryId,
        @Size(max = TicketRequestLimits.TAGS_MAX) List<@NotNull UUID> tagIds,
        @Size(max = 255) String affectedApplication,
        @Size(max = TicketRequestLimits.TEXT_MAX) String pastedText) {

    public RegisterTicketCommand toCommand() {
        return new RegisterTicketCommand(easyVistaReference, subject, priorityCode, receivedAt, description,
                errorMessage, requesterName, categoryId, subcategoryId, tagIds, affectedApplication, pastedText);
    }
}
