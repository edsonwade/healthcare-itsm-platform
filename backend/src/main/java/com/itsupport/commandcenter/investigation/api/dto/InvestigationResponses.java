package com.itsupport.commandcenter.investigation.api.dto;

import com.itsupport.commandcenter.investigation.application.InvestigationViews.InvestigationView;
import com.itsupport.commandcenter.investigation.application.InvestigationViews.SessionView;
import com.itsupport.commandcenter.investigation.application.InvestigationViews.TimeEntryView;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Response bodies of the investigation module. */
public final class InvestigationResponses {

    private InvestigationResponses() {
    }

    @Schema(description = "An investigation (Doc §3.5) with its working sessions. activeSeconds is the working "
            + "time (sum of sessions); elapsedSeconds runs from the first session to completion, or to serverTime")
    public record InvestigationResponse(UUID id, UUID ticketId, UUID cycleId, UUID analystId, String title,
            @Schema(allowableValues = {"OPEN", "COMPLETED"}) String status, String symptoms, String notes,
            String findings, String rootCause, String actionsTaken, Instant startedAt, Instant completedAt,
            long activeSeconds, long elapsedSeconds, boolean running, List<SessionResponse> sessions,
            Instant serverTime, Instant createdAt, String createdBy, Instant updatedAt, String updatedBy,
            long version) {

        public static InvestigationResponse from(InvestigationView view) {
            return new InvestigationResponse(view.id(), view.ticketId(), view.cycleId(), view.analystId(), view.title(),
                    view.status(), view.symptoms(), view.notes(), view.findings(), view.rootCause(),
                    view.actionsTaken(), view.startedAt(), view.completedAt(), view.activeSeconds(),
                    view.elapsedSeconds(), view.running(),
                    view.sessions().stream().map(SessionResponse::from).toList(), view.asOf(), view.createdAt(),
                    view.createdBy(), view.updatedAt(), view.updatedBy(), view.version());
        }
    }

    @Schema(description = "One working interval; workedSeconds runs up to now while it is running")
    public record SessionResponse(UUID id, UUID investigationId, UUID appUserId, Instant startedAt, Instant stoppedAt,
            @Schema(allowableValues = {"PAUSED", "STOPPED"}, nullable = true) String endKind, boolean running,
            long workedSeconds) {

        public static SessionResponse from(SessionView view) {
            return new SessionResponse(view.id(), view.investigationId(), view.appUserId(), view.startedAt(),
                    view.stoppedAt(), view.endKind(), view.running(), view.workedSeconds());
        }
    }

    @Schema(description = "Time in one Kanban stage; seconds runs up to now while the ticket is still in it")
    public record TimeEntryResponse(UUID id, UUID cycleId, String status, Instant enteredAt, Instant exitedAt,
            Long durationSeconds, boolean open, long seconds) {

        public static TimeEntryResponse from(TimeEntryView view) {
            return new TimeEntryResponse(view.id(), view.cycleId(), view.status(), view.enteredAt(), view.exitedAt(),
                    view.durationSeconds(), view.open(), view.seconds());
        }
    }
}
