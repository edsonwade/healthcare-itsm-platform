package com.itsupport.commandcenter.investigation.application;

import com.itsupport.commandcenter.investigation.application.InvestigationViews.InvestigationView;
import com.itsupport.commandcenter.investigation.application.InvestigationViews.SessionView;
import com.itsupport.commandcenter.investigation.application.command.InvestigationCommands.CompleteInvestigationCommand;
import com.itsupport.commandcenter.investigation.application.command.InvestigationCommands.InvestigationFields;
import com.itsupport.commandcenter.investigation.application.command.InvestigationCommands.RecordInvestigationCommand;
import com.itsupport.commandcenter.investigation.application.command.InvestigationCommands.UpdateInvestigationCommand;
import com.itsupport.commandcenter.investigation.application.port.InvestigationContextPort;
import com.itsupport.commandcenter.investigation.domain.Investigation;
import com.itsupport.commandcenter.investigation.domain.InvestigationRepository;
import com.itsupport.commandcenter.investigation.domain.InvestigationSession;
import com.itsupport.commandcenter.investigation.domain.InvestigationSessionRepository;
import com.itsupport.commandcenter.investigation.domain.InvestigationText;
import com.itsupport.commandcenter.investigation.domain.SessionEndKind;
import com.itsupport.commandcenter.shared.error.ConflictException;
import com.itsupport.commandcenter.shared.error.ForbiddenOperationException;
import com.itsupport.commandcenter.shared.error.NotFoundException;
import com.itsupport.commandcenter.shared.id.UuidGenerator;
import com.itsupport.commandcenter.ticket.application.CurrentActor;
import com.itsupport.commandcenter.ticket.application.TicketQueryService;
import com.itsupport.commandcenter.ticket.application.TicketView;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Investigations and their working sessions (APPLICATION_ARCHITECTURE.md §4: RecordInvestigation,
 * StartSession, PauseSession, StopSession). OWNER and ANALYST write. A user has at most one running
 * session, on any investigation: starting a second one is refused with 409, and the database index
 * {@code uk_inv_sessions_one_running} refuses it too when two requests race.
 */
@Service
@Transactional
@PreAuthorize("hasAnyRole('OWNER', 'ANALYST')")
public class InvestigationCommandService {

    private static final String ARCHIVED = "ARCHIVED";

    private final InvestigationRepository investigations;
    private final InvestigationSessionRepository sessions;
    private final TicketQueryService tickets;
    private final InvestigationContextPort context;
    private final UuidGenerator ids;
    private final Clock clock;
    private final CurrentActor actor;
    private final ApplicationEventPublisher events;

    public InvestigationCommandService(InvestigationRepository investigations, InvestigationSessionRepository sessions,
            TicketQueryService tickets, InvestigationContextPort context, UuidGenerator ids, Clock clock,
            CurrentActor actor, ApplicationEventPublisher events) {
        this.investigations = investigations;
        this.sessions = sessions;
        this.tickets = tickets;
        this.context = context;
        this.ids = ids;
        this.clock = clock;
        this.actor = actor;
        this.events = events;
    }

    /**
     * Records an open investigation in the ticket's current resolution cycle. The analyst is the one
     * linked to the signed-in account, if any.
     *
     * @throws NotFoundException (404) for an unknown ticket
     * @throws ConflictException (409) for an archived ticket or a ticket without a resolution cycle
     */
    public InvestigationView record(RecordInvestigationCommand command) {
        TicketView ticket = tickets.ticket(command.ticketId());
        if (ARCHIVED.equals(ticket.status())) {
            throw new ConflictException("The ticket is archived; unarchive it to investigate it.");
        }
        UUID cycleId = context.currentCycleId(ticket.id()).orElseThrow(() -> new ConflictException(
                "The ticket has no resolution cycle yet, so an investigation cannot be recorded."));
        UUID analystId = actor.userId().flatMap(context::analystIdOfUser).orElse(null);
        Investigation investigation = investigations.saveAndFlush(
                Investigation.record(ids.next(), ticket.id(), cycleId, analystId, text(command.fields())));
        return view(investigation, now());
    }

    /**
     * Replaces the text of an open investigation.
     *
     * @throws ConflictException (409) for a stale version or a completed investigation
     */
    public InvestigationView update(UpdateInvestigationCommand command) {
        Investigation investigation = load(command.investigationId(), command.expectedVersion());
        investigation.describe(text(command.fields()));
        investigations.flush();
        return view(investigation, now());
    }

    /**
     * Completes an open investigation; sessions still running on it, of any user, stop now.
     *
     * @throws ConflictException (409) for a stale version or an already completed investigation
     */
    public InvestigationView complete(CompleteInvestigationCommand command) {
        Investigation investigation = load(command.investigationId(), command.expectedVersion());
        investigation.requireOpen();
        Instant now = now();
        for (InvestigationSession running : sessions.findAllByInvestigationIdAndStoppedAtIsNull(investigation.getId())) {
            end(investigation, running, SessionEndKind.STOPPED, now);
        }
        investigation.complete(now);
        investigations.flush();
        return view(investigation, now);
    }

    /**
     * Starts (or resumes) the signed-in user's work on an open investigation.
     *
     * @throws ConflictException (409) when the user already has a running session, here or on
     *         another investigation, or the investigation is completed
     */
    public SessionView startSession(UUID investigationId) {
        UUID user = requireUser();
        Investigation investigation = load(investigationId);
        investigation.requireOpen();
        sessions.findByAppUserIdAndStoppedAtIsNull(user).ifPresent(running -> {
            throw new ConflictException(running.getInvestigationId().equals(investigationId)
                    ? "You are already working on this investigation."
                    : "You already have a running session on another investigation. Pause or stop it first.");
        });
        Instant now = now();
        investigation.markWorkStarted(now);
        InvestigationSession session;
        try {
            session = sessions.saveAndFlush(InvestigationSession.start(ids.next(), investigationId, user, now));
        } catch (DataIntegrityViolationException raced) {
            throw new ConflictException("You already have a running session. Pause or stop it first.");
        }
        investigations.flush();
        events.publishEvent(new InvestigationSessionStarted(investigationId, session.getId(),
                investigation.getTicketId(), user, now));
        return InvestigationViews.session(session, now);
    }

    /**
     * Pauses the signed-in user's running session on the investigation; resuming opens a new one.
     *
     * @throws ConflictException (409) when the user has no running session on it
     */
    public SessionView pauseSession(UUID investigationId) {
        return endOwnSession(investigationId, SessionEndKind.PAUSED);
    }

    /**
     * Stops the signed-in user's running session on the investigation.
     *
     * @throws ConflictException (409) when the user has no running session on it
     */
    public SessionView stopSession(UUID investigationId) {
        return endOwnSession(investigationId, SessionEndKind.STOPPED);
    }

    private SessionView endOwnSession(UUID investigationId, SessionEndKind kind) {
        UUID user = requireUser();
        Investigation investigation = load(investigationId);
        InvestigationSession running = sessions
                .findByInvestigationIdAndAppUserIdAndStoppedAtIsNull(investigationId, user)
                .orElseThrow(() -> new ConflictException("You have no running session on this investigation."));
        Instant now = now();
        end(investigation, running, kind, now);
        return InvestigationViews.session(running, now);
    }

    private void end(Investigation investigation, InvestigationSession running, SessionEndKind kind, Instant now) {
        running.end(kind, now);
        sessions.flush();
        events.publishEvent(new InvestigationSessionStopped(investigation.getId(), running.getId(),
                investigation.getTicketId(), running.getAppUserId(), kind.name(), running.getStartedAt(), now,
                running.workedSeconds(now)));
    }

    private Investigation load(UUID id) {
        return investigations.findById(id).orElseThrow(() -> NotFoundException.of("Investigation", id));
    }

    private Investigation load(UUID id, long expectedVersion) {
        Investigation investigation = load(id);
        if (!Objects.equals(investigation.getVersion(), expectedVersion)) {
            throw new ConflictException("The investigation was changed by someone else. Reload it and try again.");
        }
        return investigation;
    }

    private UUID requireUser() {
        return actor.userId().orElseThrow(() -> new ForbiddenOperationException(
                "Sign in with a user account to work on an investigation."));
    }

    private InvestigationView view(Investigation investigation, Instant asOf) {
        List<InvestigationSession> intervals = sessions
                .findAllByInvestigationIdOrderByStartedAtAscIdAsc(investigation.getId());
        return InvestigationViews.investigation(investigation, intervals, asOf);
    }

    private static InvestigationText text(InvestigationFields fields) {
        Objects.requireNonNull(fields, "fields");
        return new InvestigationText(fields.title(), fields.symptoms(), fields.notes(), fields.findings(),
                fields.rootCause(), fields.actionsTaken());
    }

    private Instant now() {
        return Instant.now(clock).truncatedTo(ChronoUnit.MICROS);
    }
}
