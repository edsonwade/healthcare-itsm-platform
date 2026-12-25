package com.itsupport.commandcenter.resolution.application;

import com.itsupport.commandcenter.ticket.application.TicketCreated;
import com.itsupport.commandcenter.ticket.application.TicketStatusChanged;
import java.time.Instant;
import java.util.Objects;
import org.springframework.context.event.EventListener;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Keeps resolution cycles in step with the ticket lifecycle, inside the ticket's transaction
 * (APPLICATION_ARCHITECTURE.md §2: the resolution cycle is an atomic reaction).
 *
 * <ul>
 *   <li>Registration opens cycle 1 at the instant the ticket was received (the start of its
 *       lifetime, SLA_ARCHITECTURE.md §8). It runs first, so the other reactions to the same
 *       registration (time per stage) already see the cycle.</li>
 *   <li>Entering REOPENED opens the next cycle, also first: the SLA clock and the time per stage of
 *       the same transition belong to the new cycle.</li>
 *   <li>Entering RESOLVED closes the cycle and records the resolution. It runs just before the
 *       commit, after every synchronous reaction to the transition, so the SLA clock the sla module
 *       stopped is final; a failure there still rolls the whole transition back.</li>
 * </ul>
 * Unarchiving restores the earlier status: it neither resolves nor reopens the ticket again. Status names are compared as text, which keeps the module off the ticket domain.
 */
@Component
public class ResolutionTicketEventListener {

    static final String RESOLVED = "RESOLVED";
    static final String REOPENED = "REOPENED";
    static final String ARCHIVED = "ARCHIVED";

    private final ResolutionCycleCommandService cycles;

    public ResolutionTicketEventListener(ResolutionCycleCommandService cycles) {
        this.cycles = cycles;
    }

    @EventListener
    @Order(Ordered.HIGHEST_PRECEDENCE)
    public void on(TicketCreated event) {
        cycles.openFirstCycle(event.ticketId(), cycleStart(event));
    }

    @EventListener
    @Order(Ordered.HIGHEST_PRECEDENCE)
    public void onReopened(TicketStatusChanged event) {
        if (entered(REOPENED, event)) {
            cycles.openNextCycle(event.ticketId(), event.reason(), event.at());
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
    public void onResolved(TicketStatusChanged event) {
        if (entered(RESOLVED, event)) {
            cycles.resolve(event.ticketId(), event.reason(), event.at());
        }
    }

    private static boolean entered(String status, TicketStatusChanged event) {
        return status.equals(Objects.toString(event.to(), null))
                && !ARCHIVED.equals(Objects.toString(event.from(), null));
    }

    /** When the ticket was received; the registration instant if that is unknown or later. */
    static Instant cycleStart(TicketCreated event) {
        Instant received = event.receivedAt();
        return received == null || received.isAfter(event.at()) ? event.at() : received;
    }
}
