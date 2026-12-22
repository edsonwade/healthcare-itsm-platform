package com.itsupport.commandcenter.resolution.api.dto;

import com.itsupport.commandcenter.resolution.application.ResolutionViews.CycleView;
import com.itsupport.commandcenter.resolution.application.ResolutionViews.ResolutionView;
import com.itsupport.commandcenter.resolution.application.command.CorrectResolutionCommand;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Request and response bodies of the resolution module. */
public final class ResolutionDtos {

    static final int SUMMARY_MAX = 2_000;
    static final int TEXT_MAX = 20_000;

    private ResolutionDtos() {
    }

    @Schema(description = "Corrected text; the corrected row stays as it was and the new row supersedes it")
    public record CorrectResolutionRequest(
            @NotBlank @Size(max = SUMMARY_MAX) String summary,
            @Size(max = TEXT_MAX) String rootCause,
            @Size(max = TEXT_MAX) String solution) {

        public CorrectResolutionCommand toCommand(UUID resolutionId) {
            return new CorrectResolutionCommand(resolutionId, summary, rootCause, solution);
        }
    }

    @Schema(description = "A resolution row. calendarSeconds runs from cycle start to resolution; "
            + "businessSeconds is the time the SLA clock consumed (null when no SLA policy applied). "
            + "current is false once a correction superseded it (supersededById)")
    public record ResolutionResponse(UUID id, UUID cycleId, UUID ticketId, UUID analystId, UUID supersedesId,
            UUID supersededById, boolean current, Instant resolvedAt, String resolvedBy, String summary,
            String rootCause, String solution, long calendarSeconds, Long businessSeconds,
            @Schema(allowableValues = {"RESOLVED_WITHIN_SLA", "RESOLVED_OUTSIDE_SLA", "NOT_CONFIGURED"})
            String slaOutcome,
            Instant createdAt, String createdBy) {

        public static ResolutionResponse from(ResolutionView view) {
            return new ResolutionResponse(view.id(), view.cycleId(), view.ticketId(), view.analystId(),
                    view.supersedesId(), view.supersededById(), view.current(), view.resolvedAt(), view.resolvedBy(),
                    view.summary(), view.rootCause(), view.solution(), view.calendarSeconds(),
                    view.businessSeconds(), view.slaOutcome(), view.createdAt(), view.createdBy());
        }
    }

    @Schema(description = "A resolution cycle with its resolution rows, oldest first. durationSeconds runs "
            + "from opening to closing, or to serverTime while open; slaOutcome is the current resolution's")
    public record CycleResponse(UUID id, UUID ticketId, int cycleNumber, Instant openedAt, Instant closedAt,
            boolean open, String reopenReason, long durationSeconds, String slaOutcome,
            List<ResolutionResponse> resolutions, Instant serverTime) {

        public static CycleResponse from(CycleView view) {
            return new CycleResponse(view.id(), view.ticketId(), view.cycleNumber(), view.openedAt(),
                    view.closedAt(), view.open(), view.reopenReason(), view.durationSeconds(), view.slaOutcome(),
                    view.resolutions().stream().map(ResolutionResponse::from).toList(), view.asOf());
        }
    }
}
