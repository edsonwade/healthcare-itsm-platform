package com.itsupport.commandcenter.sla.application;

import com.itsupport.commandcenter.catalog.application.CatalogQueryService;
import com.itsupport.commandcenter.shared.error.ConflictException;
import com.itsupport.commandcenter.shared.error.NotFoundException;
import com.itsupport.commandcenter.shared.id.UuidGenerator;
import com.itsupport.commandcenter.sla.domain.BusinessCalendar;
import com.itsupport.commandcenter.sla.domain.BusinessCalendarRepository;
import com.itsupport.commandcenter.sla.domain.SlaDeadlineCalculator;
import com.itsupport.commandcenter.sla.domain.SlaEvaluation;
import com.itsupport.commandcenter.sla.domain.SlaPolicy;
import com.itsupport.commandcenter.sla.domain.SlaPolicyRepository;
import com.itsupport.commandcenter.sla.domain.SlaPolicySelector;
import com.itsupport.commandcenter.sla.domain.SlaState;
import com.itsupport.commandcenter.sla.domain.SlaTracking;
import com.itsupport.commandcenter.sla.domain.SlaTrackingRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The SLA clock of resolution cycles (SLA_ARCHITECTURE.md §4–§7). Runs inside the transaction of
 * the ticket command that causes it (APPLICATION_ARCHITECTURE.md §2), so the SLA never disagrees
 * with the ticket status.
 *
 * <ul>
 *   <li>{@link #startCycle}: a cycle starts with the policy version in effect at its start
 *       ({@link SlaPolicySelector}); none means NOT_CONFIGURED. A reopen is a new cycle with the
 *       full target.</li>
 *   <li>{@link #onStatusChanged}: first response (leaving NEW), investigation start (entering
 *       IN_PROGRESS), waiting (entering/leaving WAITING) and resolution (entering RESOLVED).</li>
 *   <li>{@link #evaluate}: recomputes the state at the current time.</li>
 * </ul>
 */
@Service
@Transactional
public class SlaTrackingCommandService {

    static final String NEW = "NEW";
    static final String IN_PROGRESS = "IN_PROGRESS";
    static final String WAITING = "WAITING";
    static final String RESOLVED = "RESOLVED";

    private final SlaTrackingRepository trackings;
    private final SlaPolicyRepository policies;
    private final BusinessCalendarRepository calendars;
    private final CatalogQueryService catalog;
    private final SlaClocks clocks;
    private final UuidGenerator ids;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    public SlaTrackingCommandService(SlaTrackingRepository trackings, SlaPolicyRepository policies,
            BusinessCalendarRepository calendars, CatalogQueryService catalog, SlaClocks clocks, UuidGenerator ids,
            Clock clock, ApplicationEventPublisher events) {
        this.trackings = trackings;
        this.policies = policies;
        this.calendars = calendars;
        this.catalog = catalog;
        this.clocks = clocks;
        this.ids = ids;
        this.clock = clock;
        this.events = events;
    }

    /**
     * Starts the SLA clock of a resolution cycle.
     *
     * @param priorityCode the ticket's priority; {@code null} = no priority, so NOT_CONFIGURED
     */
    public SlaTrackingView startCycle(UUID ticketId, UUID cycleId, String priorityCode, Instant startedAt) {
        Objects.requireNonNull(ticketId, "ticketId");
        Objects.requireNonNull(cycleId, "cycleId");
        Objects.requireNonNull(startedAt, "startedAt");
        if (trackings.findByCycleId(cycleId).isPresent()) {
            throw new ConflictException("The SLA of cycle " + cycleId + " is already being tracked.");
        }
        Optional<SlaPolicy> policy = Optional.empty();
        if (priorityCode != null) {
            UUID priorityId = catalog.priority(priorityCode).id();
            UUID defaultCalendar = calendars.findByDefaultCalendarTrue().map(BusinessCalendar::getId).orElse(null);
            policy = SlaPolicySelector.select(policies.findByPriorityIdAndActiveTrue(priorityId), startedAt,
                    defaultCalendar);
        }
        SlaDeadlineCalculator slaClock = policy.map(p -> clocks.clockOf(p.terms()))
                .orElseGet(SlaDeadlineCalculator::calendarTime);
        SlaTracking tracking = SlaTracking.start(ids.next(), cycleId, ticketId, startedAt, policy.orElse(null), slaClock);
        trackings.save(tracking);
        return view(tracking, tracking.evaluate(startedAt, policy.map(SlaPolicy::terms).orElse(null), slaClock),
                policy.map(p -> p.getTimingMode().name()).orElse(null));
    }

    /**
     * Applies a ticket status change to the ticket's open cycle. Does nothing when the ticket has
     * no open cycle.
     *
     * @param from previous status name, {@code null} for none
     * @param to   new status name
     */
    public Optional<SlaTrackingView> onStatusChanged(UUID ticketId, String from, String to, Instant at) {
        Objects.requireNonNull(ticketId, "ticketId");
        Objects.requireNonNull(at, "at");
        Optional<SlaTracking> open = trackings.findFirstByTicketIdAndResolvedAtIsNull(ticketId);
        if (open.isEmpty()) {
            return Optional.empty();
        }
        SlaTracking tracking = open.get();
        SlaState before = tracking.getState();
        SlaClocks.Context context = clocks.of(tracking);
        if (NEW.equals(from)) {
            tracking.recordFirstResponse(at);
        }
        if (IN_PROGRESS.equals(to)) {
            tracking.recordInvestigationStarted(at);
        }
        if (WAITING.equals(from)) {
            tracking.endWaiting(at, context.terms(), context.clock());
        }
        if (WAITING.equals(to)) {
            tracking.startWaiting(at);
        }
        SlaEvaluation evaluation = RESOLVED.equals(to)
                ? tracking.resolve(at, context.terms(), context.clock())
                : tracking.evaluate(at, context.terms(), context.clock());
        publishIfChanged(tracking, before, at);
        return Optional.of(view(tracking, evaluation, context.timingMode()));
    }

    /**
     * Recomputes the state of a cycle now (the scheduler); a resolved cycle keeps its final values.
     * Publishes {@link SlaStateChanged} only when the stored state changes.
     */
    public SlaStateChange evaluate(UUID trackingId) {
        SlaTracking tracking = trackings.findById(trackingId)
                .orElseThrow(() -> NotFoundException.of("SLA tracking", trackingId));
        SlaState before = tracking.getState();
        SlaClocks.Context context = clocks.of(tracking);
        Instant now = clock.instant();
        SlaEvaluation evaluation = tracking.evaluate(now, context.terms(), context.clock());
        publishIfChanged(tracking, before, now);
        return new SlaStateChange(before.name(), view(tracking, evaluation, context.timingMode()));
    }

    private void publishIfChanged(SlaTracking tracking, SlaState before, Instant at) {
        if (before != tracking.getState()) {
            events.publishEvent(new SlaStateChanged(tracking.getTicketId(), tracking.getId(), tracking.getCycleId(),
                    before.name(), tracking.getState().name(), at));
        }
    }

    private static SlaTrackingView view(SlaTracking tracking, SlaEvaluation evaluation, String timingMode) {
        return SlaTrackingView.of(tracking, evaluation, timingMode);
    }
}
