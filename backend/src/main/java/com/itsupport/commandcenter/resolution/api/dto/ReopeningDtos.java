package com.itsupport.commandcenter.resolution.api.dto;

import com.itsupport.commandcenter.resolution.application.ReopenedTicketViews.InvestigationSummary;
import com.itsupport.commandcenter.resolution.application.ReopenedTicketViews.PreviousCycle;
import com.itsupport.commandcenter.resolution.application.ReopenedTicketViews.ReopenedTicketView;
import com.itsupport.commandcenter.resolution.application.ReopenedTicketViews.ResolutionSummary;
import com.itsupport.commandcenter.resolution.application.ReopenedTicketViews.SlaPerformance;
import com.itsupport.commandcenter.resolution.application.command.ReopenTicketCommand;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;

/** Request and response bodies of reopening and of the reopened tickets page. */
public final class ReopeningDtos {

    /** Limits of the status history row the reopening writes. */
    static final int REASON_MAX = 500;
    static final int NOTE_MAX = 2_000;

    private ReopeningDtos() {
    }

    @Schema(description = "Reopens a resolved ticket; version is the ticket version the caller read")
    public record ReopenTicketRequest(
            @NotBlank @Size(max = REASON_MAX) String reason,
            @Size(max = NOTE_MAX) String note,
            @NotNull @PositiveOrZero Long version) {

        public ReopenTicketCommand toCommand(UUID ticketId) {
            return new ReopenTicketCommand(ticketId, version, reason, note);
        }
    }

    @Schema(description = "A reopened ticket. previousCycle and previousInvestigation refer to the cycle before the "
            + "latest reopening, currentInvestigation to the cycle it opened; each investigation is the newest of "
            + "its cycle, null when there is none")
    public record ReopenedTicketResponse(UUID ticketId, String easyVistaReference, String priorityCode, String status,
            OriginalProblemResponse originalProblem, int reopenCount, String reopenReason, Instant reopenedAt,
            UUID currentCycleId, PreviousCycleResponse previousCycle,
            InvestigationSummaryResponse previousInvestigation, InvestigationSummaryResponse currentInvestigation) {

        public static ReopenedTicketResponse from(ReopenedTicketView view) {
            return new ReopenedTicketResponse(view.ticketId(), view.easyVistaReference(), view.priorityCode(),
                    view.status(), new OriginalProblemResponse(view.originalProblem().subject(),
                            view.originalProblem().description(), view.originalProblem().errorMessage()),
                    view.reopenCount(), view.reopenReason(), view.reopenedAt(), view.currentCycleId(),
                    PreviousCycleResponse.from(view.previousCycle()),
                    InvestigationSummaryResponse.from(view.previousInvestigation()),
                    InvestigationSummaryResponse.from(view.currentInvestigation()));
        }
    }

    @Schema(description = "The problem as registered")
    public record OriginalProblemResponse(String subject, String description, String errorMessage) {
    }

    @Schema(description = "How the previous cycle ended; resolution is the one in force (newest correction). sla is "
            + "null when no SLA clock ran for the cycle")
    public record PreviousCycleResponse(UUID id, int cycleNumber, Instant openedAt, Instant closedAt,
            ResolutionSummaryResponse resolution, SlaPerformanceResponse sla) {

        static PreviousCycleResponse from(PreviousCycle cycle) {
            return cycle == null ? null : new PreviousCycleResponse(cycle.id(), cycle.cycleNumber(), cycle.openedAt(),
                    cycle.closedAt(), ResolutionSummaryResponse.from(cycle.resolution()),
                    SlaPerformanceResponse.from(cycle.sla()));
        }
    }

    @Schema(description = "The resolution in force of a cycle")
    public record ResolutionSummaryResponse(UUID id, String summary, String rootCause, String solution,
            Instant resolvedAt, String resolvedBy, long calendarSeconds) {

        static ResolutionSummaryResponse from(ResolutionSummary resolution) {
            return resolution == null ? null : new ResolutionSummaryResponse(resolution.id(), resolution.summary(),
                    resolution.rootCause(), resolution.solution(), resolution.resolvedAt(), resolution.resolvedBy(),
                    resolution.calendarSeconds());
        }
    }

    @Schema(description = "Final SLA figures of a cycle; targetSeconds and deadlineAt are null without a policy")
    public record SlaPerformanceResponse(
            @Schema(allowableValues = {"RESOLVED_WITHIN_SLA", "RESOLVED_OUTSIDE_SLA", "NOT_CONFIGURED"}) String state,
            Long targetSeconds, Instant deadlineAt, long consumedSeconds, long waitingSeconds, Instant breachedAt) {

        static SlaPerformanceResponse from(SlaPerformance sla) {
            return sla == null ? null : new SlaPerformanceResponse(sla.state(), sla.targetSeconds(), sla.deadlineAt(),
                    sla.consumedSeconds(), sla.waitingSeconds(), sla.breachedAt());
        }
    }

    @Schema(description = "An investigation in short")
    public record InvestigationSummaryResponse(UUID id, String title,
            @Schema(allowableValues = {"OPEN", "COMPLETED"}) String status, String findings, String rootCause,
            Instant startedAt, Instant completedAt) {

        static InvestigationSummaryResponse from(InvestigationSummary investigation) {
            return investigation == null ? null : new InvestigationSummaryResponse(investigation.id(),
                    investigation.title(), investigation.status(), investigation.findings(),
                    investigation.rootCause(), investigation.startedAt(), investigation.completedAt());
        }
    }
}
