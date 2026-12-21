package com.itsupport.commandcenter.investigation.application;

import com.itsupport.commandcenter.investigation.application.InvestigationViews.InvestigationView;
import com.itsupport.commandcenter.investigation.application.InvestigationViews.SessionView;
import com.itsupport.commandcenter.investigation.application.InvestigationViews.TimeEntryView;
import com.itsupport.commandcenter.investigation.domain.Investigation;
import com.itsupport.commandcenter.investigation.domain.InvestigationRepository;
import com.itsupport.commandcenter.investigation.domain.InvestigationSession;
import com.itsupport.commandcenter.investigation.domain.InvestigationSessionRepository;
import com.itsupport.commandcenter.investigation.domain.TicketTimeEntryRepository;
import com.itsupport.commandcenter.shared.error.NotFoundException;
import com.itsupport.commandcenter.ticket.application.CurrentActor;
import com.itsupport.commandcenter.ticket.application.TicketQueryService;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Reads investigations, sessions and time per stage; every signed-in role may read. */
@Service
@Transactional(readOnly = true)
public class InvestigationQueryService {

    private final InvestigationRepository investigations;
    private final InvestigationSessionRepository sessions;
    private final TicketTimeEntryRepository timeEntries;
    private final TicketQueryService tickets;
    private final Clock clock;
    private final CurrentActor actor;

    public InvestigationQueryService(InvestigationRepository investigations, InvestigationSessionRepository sessions,
            TicketTimeEntryRepository timeEntries, TicketQueryService tickets, Clock clock, CurrentActor actor) {
        this.investigations = investigations;
        this.sessions = sessions;
        this.timeEntries = timeEntries;
        this.tickets = tickets;
        this.clock = clock;
        this.actor = actor;
    }

    /**
     * The ticket's investigations, oldest first.
     *
     * @throws NotFoundException (404) for an unknown ticket
     */
    public List<InvestigationView> forTicket(UUID ticketId) {
        tickets.ticket(ticketId);
        Instant now = now();
        List<Investigation> found = investigations.findAllByTicketIdOrderByCreatedAtAscIdAsc(ticketId);
        if (found.isEmpty()) {
            return List.of();
        }
        Map<UUID, List<InvestigationSession>> byInvestigation = sessions
                .findAllByInvestigationIdInOrderByStartedAtAscIdAsc(found.stream().map(Investigation::getId).toList())
                .stream()
                .collect(Collectors.groupingBy(InvestigationSession::getInvestigationId));
        return found.stream()
                .map(investigation -> InvestigationViews.investigation(investigation,
                        byInvestigation.getOrDefault(investigation.getId(), List.of()), now))
                .toList();
    }

    /** @throws NotFoundException (404) for an unknown investigation */
    public InvestigationView investigation(UUID id) {
        Investigation investigation = investigations.findById(id)
                .orElseThrow(() -> NotFoundException.of("Investigation", id));
        return InvestigationViews.investigation(investigation,
                sessions.findAllByInvestigationIdOrderByStartedAtAscIdAsc(id), now());
    }

    /** The signed-in user's running session, on any investigation; empty when there is none. */
    public Optional<SessionView> currentSession() {
        Instant now = now();
        return actor.userId()
                .flatMap(sessions::findByAppUserIdAndStoppedAtIsNull)
                .map(session -> InvestigationViews.session(session, now));
    }

    /**
     * Time the ticket spent in each Kanban stage, oldest first; the current stage runs up to now.
     *
     * @throws NotFoundException (404) for an unknown ticket
     */
    public List<TimeEntryView> timeEntries(UUID ticketId) {
        tickets.ticket(ticketId);
        Instant now = now();
        return timeEntries.findAllByTicketIdOrderByEnteredAtAscIdAsc(ticketId).stream()
                .map(entry -> InvestigationViews.timeEntry(entry, now))
                .toList();
    }

    private Instant now() {
        return Instant.now(clock).truncatedTo(ChronoUnit.MICROS);
    }
}
