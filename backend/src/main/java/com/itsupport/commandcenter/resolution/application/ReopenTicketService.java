package com.itsupport.commandcenter.resolution.application;

import com.itsupport.commandcenter.resolution.application.ResolutionViews.CycleView;
import com.itsupport.commandcenter.resolution.application.command.ReopenTicketCommand;
import com.itsupport.commandcenter.resolution.domain.ResolutionCycle;
import com.itsupport.commandcenter.resolution.domain.ResolutionCycleRepository;
import com.itsupport.commandcenter.shared.error.ConflictException;
import com.itsupport.commandcenter.shared.error.DomainRuleViolationException;
import com.itsupport.commandcenter.shared.error.InvalidStateException;
import com.itsupport.commandcenter.shared.error.NotFoundException;
import com.itsupport.commandcenter.ticket.application.TicketCommandService;
import com.itsupport.commandcenter.ticket.application.command.ChangeTicketStatusCommand;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * ReopenTicket: the lifecycle transition RESOLVED → REOPENED. The ticket module checks the version,
 * the lifecycle and the reason and writes the status history; the reactions to that transition open
 * the new cycle and start its SLA clock in the same transaction. A Kanban move to REOPENED takes the
 * same path, so both ways of reopening record the same data. OWNER and ANALYST write.
 */
@Service
@Transactional
@PreAuthorize("hasAnyRole('OWNER', 'ANALYST')")
public class ReopenTicketService {

    private final TicketCommandService tickets;
    private final ResolutionCycleRepository cycles;

    public ReopenTicketService(TicketCommandService tickets, ResolutionCycleRepository cycles) {
        this.tickets = tickets;
        this.cycles = cycles;
    }

    /**
     * Reopens the ticket.
     *
     * @return the cycle the reopening opened
     * @throws NotFoundException (404) for an unknown ticket
     * @throws ConflictException (409) for a stale version or a ticket that is not resolved
     * @throws DomainRuleViolationException (422) without a reason
     */
    public CycleView reopen(ReopenTicketCommand command) {
        tickets.changeStatus(ChangeTicketStatusCommand.of(command.ticketId(), command.expectedVersion(),
                ResolutionTicketEventListener.REOPENED, command.reason(), command.note()));
        ResolutionCycle opened = cycles.findByTicketIdAndClosedAtIsNull(command.ticketId())
                .orElseThrow(() -> new InvalidStateException("resolution.reopen.no-cycle"));
        return ResolutionViews.cycle(opened, List.of(), opened.getOpenedAt());
    }
}
