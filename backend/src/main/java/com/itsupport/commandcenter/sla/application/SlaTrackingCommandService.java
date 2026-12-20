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
import com.itsupport.commandcenter.sla.domain.SlaPolicyTerms;
import com.itsupport.commandcenter.sla.domain.SlaState;
import com.itsupport.commandcenter.sla.domain.SlaTimingMode;
import com.itsupport.commandcenter.sla.domain.SlaTracking;
import com.itsupport.commandcenter.sla.domain.SlaTrackingRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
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
    private final UuidGenerator ids;
    private final Clock clock;

    public SlaTrackingCommandService(SlaTrackingRepository trackings, SlaPolicyRepository policies,
            BusinessCalendarRepository calendars, CatalogQueryService catalog, UuidGenerator ids, Clock clock) {
        this.trackings = trackings;
        this.policies = policies;
        this.calendars = calendars;
        this.catalog = catalog;
        this.ids = ids;
        this.clock = clock;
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
        SlaDeadlineCalculator slaClock = policy.map(p -> clockOf(p.terms())).orElseGet(SlaDeadlineCalculator::calendarTime);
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
        Context context = context(tracking);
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
        return Optional.of(view(tracking, evaluation, context.timingMode()));
    }

    /** Recomputes the state of a cycle now; a resolved cycle keeps its final values. */
    public SlaStateChange evaluate(UUID trackingId) {
        SlaTracking tracking = trackings.findById(trackingId)
                .orElseThrow(() -> NotFoundException.of("SLA tracking", trackingId));
        SlaState before = tracking.getState();
        Context context = context(tracking);
        SlaEvaluation evaluation = tracking.evaluate(clock.instant(), context.terms(), context.clock());
        return new SlaStateChange(before.name(), view(tracking, evaluation, context.timingMode()));
    }

    private Context context(SlaTracking tracking) {
        if (tracking.getPolicyId() == null) {
            return new Context(null, SlaDeadlineCalculator.calendarTime(), null);
        }
        SlaPolicy policy = policies.findById(tracking.getPolicyId())
                .orElseThrow(() -> NotFoundException.of("SLA policy", tracking.getPolicyId()));
        SlaPolicyTerms terms = policy.terms();
        return new Context(terms, clockOf(terms), terms.timingMode().name());
    }

    private SlaDeadlineCalculator clockOf(SlaPolicyTerms terms) {
        if (terms.timingMode() != SlaTimingMode.BUSINESS) {
            return SlaDeadlineCalculator.forPolicy(terms, null);
        }
        BusinessCalendar calendar = calendars.findById(terms.calendarId())
                .orElseThrow(() -> NotFoundException.of("Business calendar", terms.calendarId()));
        return SlaDeadlineCalculator.forPolicy(terms, calendar.toSlaCalendar());
    }

    private static SlaTrackingView view(SlaTracking tracking, SlaEvaluation evaluation, String timingMode) {
        return SlaTrackingView.of(tracking, evaluation, timingMode);
    }

    private record Context(SlaPolicyTerms terms, SlaDeadlineCalculator clock, String timingMode) {
    }
}
