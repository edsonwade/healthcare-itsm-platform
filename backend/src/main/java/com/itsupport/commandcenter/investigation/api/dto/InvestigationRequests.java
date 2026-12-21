package com.itsupport.commandcenter.investigation.api.dto;

import com.itsupport.commandcenter.investigation.application.command.InvestigationCommands.CompleteInvestigationCommand;
import com.itsupport.commandcenter.investigation.application.command.InvestigationCommands.InvestigationFields;
import com.itsupport.commandcenter.investigation.application.command.InvestigationCommands.RecordInvestigationCommand;
import com.itsupport.commandcenter.investigation.application.command.InvestigationCommands.UpdateInvestigationCommand;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/** Request bodies for investigations (Doc §3.5 fields). */
public final class InvestigationRequests {

    static final int TITLE_MAX = 255;
    static final int TEXT_MAX = 20_000;

    private InvestigationRequests() {
    }

    @Schema(description = "A new investigation; only the title is required")
    public record RecordInvestigationRequest(
            @NotBlank @Size(max = TITLE_MAX) String title,
            @Size(max = TEXT_MAX) String symptoms,
            @Size(max = TEXT_MAX) String notes,
            @Size(max = TEXT_MAX) String findings,
            @Size(max = TEXT_MAX) String rootCause,
            @Size(max = TEXT_MAX) String actionsTaken) {

        public RecordInvestigationCommand toCommand(UUID ticketId) {
            return new RecordInvestigationCommand(ticketId,
                    new InvestigationFields(title, symptoms, notes, findings, rootCause, actionsTaken));
        }
    }

    @Schema(description = "Replaces every text field; needs the version last read")
    public record UpdateInvestigationRequest(
            @NotBlank @Size(max = TITLE_MAX) String title,
            @Size(max = TEXT_MAX) String symptoms,
            @Size(max = TEXT_MAX) String notes,
            @Size(max = TEXT_MAX) String findings,
            @Size(max = TEXT_MAX) String rootCause,
            @Size(max = TEXT_MAX) String actionsTaken,
            @NotNull @PositiveOrZero Long version) {

        public UpdateInvestigationCommand toCommand(UUID investigationId) {
            return new UpdateInvestigationCommand(investigationId, version,
                    new InvestigationFields(title, symptoms, notes, findings, rootCause, actionsTaken));
        }
    }

    @Schema(description = "Completes the investigation; needs the version last read")
    public record CompleteInvestigationRequest(@NotNull @PositiveOrZero Long version) {

        public CompleteInvestigationCommand toCommand(UUID investigationId) {
            return new CompleteInvestigationCommand(investigationId, version);
        }
    }
}
