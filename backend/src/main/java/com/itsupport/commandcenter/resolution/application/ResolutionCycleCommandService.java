package com.itsupport.commandcenter.resolution.application;

import com.itsupport.commandcenter.resolution.application.port.ResolutionContextPort;
import com.itsupport.commandcenter.resolution.application.port.ResolutionContextPort.CycleSla;
import com.itsupport.commandcenter.resolution.domain.Resolution;
import com.itsupport.commandcenter.resolution.domain.ResolutionCycle;
import com.itsupport.commandcenter.resolution.domain.ResolutionCycleRepository;
import com.itsupport.commandcenter.resolution.domain.ResolutionMeasure;
import com.itsupport.commandcenter.resolution.domain.ResolutionRepository;
import com.itsupport.commandcenter.resolution.domain.ResolutionText;
import com.itsupport.commandcenter.resolution.domain.SlaOutcome;
import com.itsupport.commandcenter.shared.error.InvalidStateException;
import com.itsupport.commandcenter.shared.id.UuidGenerator;
import com.itsupport.commandcenter.ticket.application.CurrentActor;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Resolution cycles behind the ResolveTicket and ReopenTicket use cases (APPLICATION_ARCHITECTURE.md
 * §3: entering RESOLVED records a resolution and closes the cycle; entering REOPENED needs a reason
 * and opens a new cycle). Called inside the transaction of the ticket registration or status change, so the cycle, the resolution and the status commit or roll
 * back together. Not callable from the web: only the ticket event listener uses it.
 */
@Service
@Transactional(propagation = Propagation.MANDATORY)
public class ResolutionCycleCommandService {

    private static final Logger LOG = LoggerFactory.getLogger(ResolutionCycleCommandService.class);

    private final ResolutionCycleRepository cycles;
    private final ResolutionRepository resolutions;
    private final ResolutionContextPort context;
    private final UuidGenerator ids;
    private final CurrentActor actor;
    private final ApplicationEventPublisher events;

    public ResolutionCycleCommandService(ResolutionCycleRepository cycles, ResolutionRepository resolutions,
            ResolutionContextPort context, UuidGenerator ids, CurrentActor actor, ApplicationEventPublisher events) {
        this.cycles = cycles;
        this.resolutions = resolutions;
        this.context = context;
        this.ids = ids;
        this.actor = actor;
        this.events = events;
    }

    /**
     * Opens cycle 1 of a newly registered ticket at {@code openedAt}. A ticket that already has a
     * cycle keeps it.
     */
    public void openFirstCycle(UUID ticketId, Instant openedAt) {
        Objects.requireNonNull(ticketId, "ticketId");
        Objects.requireNonNull(openedAt, "openedAt");
        if (!cycles.existsByTicketId(ticketId)) {
            cycles.saveAndFlush(ResolutionCycle.openFirst(ids.next(), ticketId, openedAt));
        }
    }

    /**
     * ReopenTicket: opens the next cycle at {@code at}. Earlier cycles, their resolutions and their
     * SLA results are left as they are.
     *
     * @param reason why the ticket was reopened (required)
     */
    public ResolutionCycle openNextCycle(UUID ticketId, String reason, Instant at) {
        Objects.requireNonNull(ticketId, "ticketId");
        Objects.requireNonNull(at, "at");
        ResolutionCycle next = cycles.findFirstByTicketIdOrderByCycleNumberDesc(ticketId)
                .map(latest -> latest.openNext(ids.next(), reason, at))
                .orElseGet(() -> ResolutionCycle.openAfterUnrecorded(ids.next(), ticketId, reason, at));
        ResolutionCycle saved = cycles.saveAndFlush(next);
        events.publishEvent(new TicketReopened(ticketId, saved.getId(), saved.getCycleNumber(),
                saved.getReopenReason(), at));
        return saved;
    }

    /**
     * ResolveTicket: closes the ticket's open cycle at {@code at} and records its resolution with
     * the calendar duration of the cycle and the SLA result the sla module stored for it (the SLA
     * clock has already been stopped in this transaction).
     *
     * <p>A ticket without an open cycle (registered before cycles were recorded, or reopened before
     * reopening opened new ones) is resolved without a resolution row; this is logged.
     *
     * @param summary the resolution summary (the transition reason, required to resolve)
     * @return the recorded resolution, empty when the ticket had no open cycle
     */
    public Optional<Resolution> resolve(UUID ticketId, String summary, Instant at) {
        Objects.requireNonNull(ticketId, "ticketId");
        Objects.requireNonNull(at, "at");
        Optional<ResolutionCycle> open = cycles.findByTicketIdAndClosedAtIsNull(ticketId);
        if (open.isEmpty()) {
            LOG.warn("Ticket {} was resolved without an open resolution cycle; no resolution was recorded.",
                    ticketId);
            return Optional.empty();
        }
        ResolutionCycle cycle = open.get();
        cycle.close(at);
        cycles.flush();
        ResolutionMeasure measure = measure(cycle, at);
        UUID analystId = actor.userId().flatMap(context::analystIdOfUser).orElse(null);
        Resolution resolution = resolutions.saveAndFlush(Resolution.record(ids.next(), cycle.getId(), ticketId,
                analystId, at, actor.name(), new ResolutionText(summary, null, null), measure));
        events.publishEvent(new TicketResolved(ticketId, cycle.getId(), cycle.getCycleNumber(), resolution.getId(),
                measure.outcome().name(), at));
        return Optional.of(resolution);
    }

    private ResolutionMeasure measure(ResolutionCycle cycle, Instant at) {
        long calendarSeconds = cycle.calendarSecondsUntil(at);
        Optional<CycleSla> sla = context.slaOfCycle(cycle.getId());
        if (sla.isEmpty() || !sla.get().configured()) {
            return new ResolutionMeasure(calendarSeconds, null, SlaOutcome.NOT_CONFIGURED);
        }
        CycleSla stored = sla.get();
        SlaOutcome outcome = switch (stored.state()) {
            case "RESOLVED_WITHIN_SLA" -> SlaOutcome.RESOLVED_WITHIN_SLA;
            case "RESOLVED_OUTSIDE_SLA" -> SlaOutcome.RESOLVED_OUTSIDE_SLA;
            default -> throw new InvalidStateException("resolution.sla.not-resolved", cycle.getId(),
                    stored.state());
        };
        return new ResolutionMeasure(calendarSeconds, stored.consumedSeconds(), outcome);
    }
}
