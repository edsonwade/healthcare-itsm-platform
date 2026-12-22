package com.itsupport.commandcenter.resolution.application;

import com.itsupport.commandcenter.resolution.domain.Resolution;
import com.itsupport.commandcenter.resolution.domain.ResolutionCycle;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Read models of the resolution module (no entity leaves the module). */
public final class ResolutionViews {

    private ResolutionViews() {
    }

    /**
     * One resolution row.
     *
     * @param supersededById the correction that replaced this row, {@code null} while it is current
     * @param current        the row in force: not superseded
     */
    public record ResolutionView(UUID id, UUID cycleId, UUID ticketId, UUID analystId, UUID supersedesId,
            UUID supersededById, boolean current, Instant resolvedAt, String resolvedBy, String summary,
            String rootCause, String solution, long calendarSeconds, Long businessSeconds, String slaOutcome,
            Instant createdAt, String createdBy) {
    }

    /**
     * One resolution cycle with its resolution rows, oldest first (the current one and the ones it
     * superseded).
     *
     * @param durationSeconds calendar seconds from opening to closing, or to {@code asOf} while open
     * @param slaOutcome      the outcome of the current resolution, {@code null} while open
     */
    public record CycleView(UUID id, UUID ticketId, int cycleNumber, Instant openedAt, Instant closedAt,
            boolean open, String reopenReason, long durationSeconds, String slaOutcome,
            List<ResolutionView> resolutions, Instant asOf) {
    }

    static ResolutionView resolution(Resolution resolution, UUID supersededById) {
        return new ResolutionView(resolution.getId(), resolution.getCycleId(), resolution.getTicketId(),
                resolution.getAnalystId(), resolution.getSupersedesId(), supersededById, supersededById == null,
                resolution.getResolvedAt(), resolution.getResolvedBy(), resolution.getSummary(),
                resolution.getRootCause(), resolution.getSolution(), resolution.getCalendarSeconds(),
                resolution.getBusinessSeconds(), resolution.getSlaOutcome().name(), resolution.getCreatedAt(),
                resolution.getCreatedBy());
    }

    static CycleView cycle(ResolutionCycle cycle, List<ResolutionView> resolutions, Instant asOf) {
        String outcome = resolutions.stream().filter(ResolutionView::current).map(ResolutionView::slaOutcome)
                .reduce((first, second) -> second).orElse(null);
        return new CycleView(cycle.getId(), cycle.getTicketId(), cycle.getCycleNumber(), cycle.getOpenedAt(),
                cycle.getClosedAt(), cycle.isOpen(), cycle.getReopenReason(), cycle.calendarSecondsUntil(asOf),
                outcome, resolutions, asOf);
    }
}
