package com.itsupport.commandcenter.ticket.application;

import com.itsupport.commandcenter.catalog.application.CatalogQueryService;
import com.itsupport.commandcenter.shared.error.ConflictException;
import com.itsupport.commandcenter.shared.error.NotFoundException;
import com.itsupport.commandcenter.shared.id.UuidGenerator;
import com.itsupport.commandcenter.ticket.application.command.ArchiveTicketCommand;
import com.itsupport.commandcenter.ticket.application.command.ChangeTicketStatusCommand;
import com.itsupport.commandcenter.ticket.application.command.RegisterTicketCommand;
import com.itsupport.commandcenter.ticket.domain.EasyVistaReference;
import com.itsupport.commandcenter.ticket.domain.StatusChange;
import com.itsupport.commandcenter.ticket.domain.Ticket;
import com.itsupport.commandcenter.ticket.domain.TicketRepository;
import com.itsupport.commandcenter.ticket.domain.TicketStatus;
import com.itsupport.commandcenter.ticket.domain.TicketStatusHistory;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.AuditorAware;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Ticket registration and lifecycle use cases (APPLICATION_ARCHITECTURE.md §3–§4): one transaction
 * per method, the history row written with the status change, and the event published inside the
 * transaction for AFTER_COMMIT listeners.
 *
 * <p>OWNER and ANALYST only (the filter chain already keeps VIEWER out of writes). A change carries
 * the version the caller read and fails with 409 when it changed. The actor in the history is the
 * same user id that JPA auditing records.
 */
@Service
@Transactional
@PreAuthorize("hasAnyRole('OWNER', 'ANALYST')")
public class TicketCommandService {

    private static final String SYSTEM_ACTOR = "system";

    private final TicketRepository tickets;
    private final CatalogQueryService catalog;
    private final UuidGenerator ids;
    private final Clock clock;
    private final AuditorAware<String> auditor;
    private final ApplicationEventPublisher events;

    public TicketCommandService(TicketRepository tickets, CatalogQueryService catalog, UuidGenerator ids,
            Clock clock, AuditorAware<String> auditor, ApplicationEventPublisher events) {
        this.tickets = tickets;
        this.catalog = catalog;
        this.ids = ids;
        this.clock = clock;
        this.auditor = auditor;
        this.events = events;
    }

    /**
     * Registers a ticket in NEW with its first history row.
     *
     * @throws ConflictException (409) when the EasyVista reference is already registered
     */
    public TicketView register(RegisterTicketCommand command) {
        EasyVistaReference reference = new EasyVistaReference(command.easyVistaReference());
        if (tickets.existsByEasyvistaReference(reference.value())) {
            throw new ConflictException("A ticket with EasyVista reference '" + reference + "' already exists.");
        }
        catalog.requireValidClassification(command.categoryId(), command.subcategoryId());
        StatusChange registration = change(null, null);
        Ticket ticket = Ticket.register(ids.next(), reference, command.subject(), command.priorityCode(),
                command.receivedAt(), registration);
        ticket.describe(command.description(), command.errorMessage(), command.requesterName());
        ticket.classify(command.categoryId(), command.subcategoryId());
        Ticket saved = tickets.saveAndFlush(ticket);
        events.publishEvent(new TicketCreated(saved.getId(), reference.value(), saved.getPriorityCode(),
                saved.getReceivedAt(), registration.at()));
        return TicketViews.ticket(saved);
    }

    /**
     * Moves a ticket along the lifecycle (archiving included) and appends the history row.
     *
     * @throws NotFoundException (404) for an unknown ticket
     * @throws ConflictException (409) for a stale version, the same state or a forbidden move
     */
    public TicketView changeStatus(ChangeTicketStatusCommand command) {
        Objects.requireNonNull(command.target(), "target");
        Ticket ticket = load(command.ticketId(), command.expectedVersion());
        TicketStatus from = ticket.getStatus();
        TicketStatusHistory row = ticket.changeStatus(command.target(), change(command.reason(), command.note()));
        return saved(ticket, from, row);
    }

    /** Archives a ticket: NEW, TO_DO and RESOLVED tickets only (APPLICATION_ARCHITECTURE.md §3). */
    public TicketView archive(ArchiveTicketCommand command) {
        return changeStatus(new ChangeTicketStatusCommand(command.ticketId(), command.expectedVersion(),
                TicketStatus.ARCHIVED, command.reason(), command.note()));
    }

    /**
     * Restores the status an archived ticket had before archiving.
     *
     * @throws ConflictException (409) for a stale version or a ticket that is not archived
     */
    public TicketView unarchive(ArchiveTicketCommand command) {
        Ticket ticket = load(command.ticketId(), command.expectedVersion());
        TicketStatus from = ticket.getStatus();
        TicketStatusHistory row = ticket.unarchive(change(command.reason(), command.note()));
        return saved(ticket, from, row);
    }

    private Ticket load(UUID id, long expectedVersion) {
        Ticket ticket = tickets.findById(id).orElseThrow(() -> NotFoundException.of("Ticket", id));
        if (!Objects.equals(ticket.getVersion(), expectedVersion)) {
            throw new ConflictException("The ticket was changed by someone else. Reload it and try again.");
        }
        return ticket;
    }

    private TicketView saved(Ticket ticket, TicketStatus from, TicketStatusHistory row) {
        tickets.flush();
        events.publishEvent(new TicketStatusChanged(ticket.getId(), row.getId(), from, row.getNewStatus(),
                row.getReason(), row.getChangedAt()));
        return TicketViews.ticket(ticket);
    }

    private StatusChange change(String reason, String note) {
        Instant now = Instant.now(clock).truncatedTo(ChronoUnit.MICROS);
        String actor = auditor.getCurrentAuditor().orElse(SYSTEM_ACTOR);
        return new StatusChange(ids.next(), now, actor, reason, note);
    }
}
