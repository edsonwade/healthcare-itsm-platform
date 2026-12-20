package com.itsupport.commandcenter.sla.application;

import com.itsupport.commandcenter.shared.error.NotFoundException;
import com.itsupport.commandcenter.sla.domain.BusinessCalendarRepository;
import com.itsupport.commandcenter.sla.domain.SlaEvaluation;
import com.itsupport.commandcenter.sla.domain.SlaPolicy;
import com.itsupport.commandcenter.sla.domain.SlaPolicyRepository;
import com.itsupport.commandcenter.sla.domain.SlaTracking;
import com.itsupport.commandcenter.sla.domain.SlaTrackingRepository;
import com.itsupport.commandcenter.ticket.application.TicketQueryService;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reads of the SLA module: policy versions, business calendars and the live SLA of a ticket. Every
 * signed-in role may read. A ticket's SLA is computed at the current time without being stored
 * (the scheduler stores it), so a countdown read between two scheduler runs is still exact.
 */
@Service
@Transactional(readOnly = true)
public class SlaQueryService {

    private final SlaPolicyRepository policies;
    private final BusinessCalendarRepository calendars;
    private final SlaTrackingRepository trackings;
    private final SlaClocks clocks;
    private final TicketQueryService tickets;
    private final Clock clock;

    public SlaQueryService(SlaPolicyRepository policies, BusinessCalendarRepository calendars,
            SlaTrackingRepository trackings, SlaClocks clocks, TicketQueryService tickets, Clock clock) {
        this.policies = policies;
        this.calendars = calendars;
        this.trackings = trackings;
        this.clocks = clocks;
        this.tickets = tickets;
        this.clock = clock;
    }

    /** Policy versions, newest first; retired versions only when asked for. */
    public List<SlaPolicyView> policies(boolean includeInactive) {
        return policies.findAll(Sort.by(Sort.Order.desc("effectiveFrom"), Sort.Order.desc("id"))).stream()
                .filter(policy -> includeInactive || policy.isActive())
                .map(SlaPolicyView::of)
                .toList();
    }

    public SlaPolicyView policy(UUID id) {
        SlaPolicy policy = policies.findById(id).orElseThrow(() -> NotFoundException.of("SLA policy", id));
        return SlaPolicyView.of(policy);
    }

    /** Business calendars by name. */
    public List<SlaCalendarView> calendars() {
        return calendars.findAll(Sort.by("name")).stream().map(SlaCalendarView::of).toList();
    }

    public SlaCalendarView calendar(UUID id) {
        return calendars.findById(id).map(SlaCalendarView::of)
                .orElseThrow(() -> NotFoundException.of("Business calendar", id));
    }

    /** The SLA of a ticket now: its latest cycle, live, and the outcome of the earlier ones. */
    public TicketSlaView ticketSla(UUID ticketId) {
        tickets.ticket(ticketId);
        Instant now = clock.instant();
        List<SlaTracking> cycles = trackings.findByTicketIdOrderByCycleStartedAtAsc(ticketId);
        if (cycles.isEmpty()) {
            return new TicketSlaView(ticketId, now, null, null, false, List.of());
        }
        List<SlaTrackingView> previous = new ArrayList<>();
        for (SlaTracking cycle : cycles.subList(0, cycles.size() - 1)) {
            previous.add(live(cycle, now));
        }
        SlaTracking latest = cycles.get(cycles.size() - 1);
        SlaClocks.Context context = clocks.of(latest);
        SlaEvaluation evaluation = latest.snapshot(now, context.terms(), context.clock());
        boolean ticking = latest.isOpen() && !evaluation.paused();
        Instant transition = ticking ? context.clock().nextWorkingTransition(now) : null;
        boolean running = ticking && context.clock().isCounting(now);
        return new TicketSlaView(ticketId, now, SlaTrackingView.of(latest, evaluation, context.timingMode()), transition,
                running, List.copyOf(previous));
    }

    /** Ids of the cycles still open, for the evaluation scheduler. */
    public List<UUID> openTrackingIds() {
        return trackings.findByResolvedAtIsNull().stream().map(SlaTracking::getId).toList();
    }

    private SlaTrackingView live(SlaTracking tracking, Instant now) {
        SlaClocks.Context context = clocks.of(tracking);
        return SlaTrackingView.of(tracking, tracking.snapshot(now, context.terms(), context.clock()),
                context.timingMode());
    }
}
