package com.itsupport.commandcenter.ticket.application;

import com.itsupport.commandcenter.catalog.application.CatalogQueryService;
import com.itsupport.commandcenter.catalog.application.TagView;
import com.itsupport.commandcenter.shared.error.ConflictException;
import com.itsupport.commandcenter.shared.error.DomainRuleViolationException;
import com.itsupport.commandcenter.shared.error.NotFoundException;
import com.itsupport.commandcenter.shared.id.UuidGenerator;
import com.itsupport.commandcenter.ticket.application.command.ArchiveTicketCommand;
import com.itsupport.commandcenter.ticket.application.command.ChangeTicketStatusCommand;
import com.itsupport.commandcenter.ticket.application.command.RegisterTicketCommand;
import com.itsupport.commandcenter.ticket.application.command.UpdateTicketCommand;
import com.itsupport.commandcenter.ticket.domain.EasyVistaReference;
import com.itsupport.commandcenter.ticket.domain.FavoriteRepository;
import com.itsupport.commandcenter.ticket.domain.StatusChange;
import com.itsupport.commandcenter.ticket.domain.Ticket;
import com.itsupport.commandcenter.ticket.domain.TicketRepository;
import com.itsupport.commandcenter.ticket.domain.TicketStatus;
import com.itsupport.commandcenter.ticket.domain.TicketStatusHistory;
import com.itsupport.commandcenter.ticket.domain.TicketTag;
import com.itsupport.commandcenter.ticket.domain.TicketTagRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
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

    private final TicketRepository tickets;
    private final TicketTagRepository ticketTags;
    private final FavoriteRepository favorites;
    private final CatalogQueryService catalog;
    private final UuidGenerator ids;
    private final Clock clock;
    private final CurrentActor actor;
    private final ApplicationEventPublisher events;

    public TicketCommandService(TicketRepository tickets, TicketTagRepository ticketTags, FavoriteRepository favorites,
            CatalogQueryService catalog, UuidGenerator ids, Clock clock, CurrentActor actor,
            ApplicationEventPublisher events) {
        this.tickets = tickets;
        this.ticketTags = ticketTags;
        this.favorites = favorites;
        this.catalog = catalog;
        this.ids = ids;
        this.clock = clock;
        this.actor = actor;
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
            throw new ConflictException("ticket.reference.taken", reference);
        }
        catalog.requireValidClassification(command.categoryId(), command.subcategoryId());
        Set<UUID> tagIds = requireKnownTags(command.tagIds());
        StatusChange registration = change(null, null);
        Ticket ticket = Ticket.register(ids.next(), reference, command.subject(), command.priorityCode(),
                command.receivedAt(), registration);
        ticket.describe(command.description(), command.errorMessage(), command.requesterName(), command.affectedApplication());
        ticket.recordPastedText(command.pastedText());
        ticket.classify(command.categoryId(), command.subcategoryId());
        Ticket saved = tickets.saveAndFlush(ticket);
        replaceTags(saved.getId(), tagIds);
        events.publishEvent(new TicketCreated(saved.getId(), reference.value(), saved.getPriorityCode(),
                saved.getReceivedAt(), registration.at()));
        return view(saved);
    }

    /**
     * Replaces the editable fields and the tags. The version goes up when a ticket field changes;
     * tags live in their own table, so a tags-only edit does not raise it.
     *
     * @throws ConflictException (409) for a stale version, an archived ticket or a reference
     *         already used by another ticket
     */
    public TicketView update(UpdateTicketCommand command) {
        Ticket ticket = load(command.ticketId(), command.expectedVersion());
        ticket.requireEditable();
        EasyVistaReference reference = new EasyVistaReference(command.easyVistaReference());
        if (tickets.existsByEasyvistaReferenceAndIdNot(reference.value(), ticket.getId())) {
            throw new ConflictException("ticket.reference.taken", reference);
        }
        catalog.requireValidClassification(command.categoryId(), command.subcategoryId());
        Set<UUID> tagIds = requireKnownTags(command.tagIds());
        ticket.correct(reference, command.subject(), command.priorityCode(), command.receivedAt());
        ticket.describe(command.description(), command.errorMessage(), command.requesterName(), command.affectedApplication());
        ticket.recordPastedText(command.pastedText());
        ticket.classify(command.categoryId(), command.subcategoryId());
        replaceTags(ticket.getId(), tagIds);
        tickets.flush();
        events.publishEvent(new TicketUpdated(ticket.getId(), now()));
        return view(ticket);
    }

    /**
     * Moves a ticket along the lifecycle (archiving included) and appends the history row.
     *
     * @throws NotFoundException (404) for an unknown ticket
     * @throws ConflictException (409) for a stale version, the same state or a forbidden move
     * @throws DomainRuleViolationException (422) when resolving without a summary (the reason): the
     *         resolution module records it as the resolution summary (TASK-033)
     */
    public TicketView changeStatus(ChangeTicketStatusCommand command) {
        Objects.requireNonNull(command.target(), "target");
        if (command.target() == TicketStatus.RESOLVED && (command.reason() == null || command.reason().isBlank())) {
            throw new DomainRuleViolationException("ticket.resolve.summary-required");
        }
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
        requireVersion(ticket, expectedVersion);
        return ticket;
    }

    private static void requireVersion(Ticket ticket, long expectedVersion) {
        if (!Objects.equals(ticket.getVersion(), expectedVersion)) {
            throw new ConflictException("ticket.changed");
        }
    }

    private TicketView saved(Ticket ticket, TicketStatus from, TicketStatusHistory row) {
        tickets.flush();
        events.publishEvent(new TicketStatusChanged(ticket.getId(), row.getId(), from, row.getNewStatus(),
                row.getReason(), row.getChangedAt()));
        return view(ticket);
    }

    /** The distinct tag ids, each an existing catalog tag (422 otherwise). */
    private Set<UUID> requireKnownTags(List<UUID> requested) {
        if (requested == null || requested.isEmpty()) {
            return Set.of();
        }
        Set<UUID> wanted = new LinkedHashSet<>(requested);
        if (wanted.contains(null)) {
            throw new DomainRuleViolationException("ticket.tag.id-missing");
        }
        Set<UUID> known = catalog.tags().stream().map(TagView::id).collect(Collectors.toSet());
        if (!known.containsAll(wanted)) {
            throw new DomainRuleViolationException("ticket.tags.unknown");
        }
        return wanted;
    }

    private void replaceTags(UUID ticketId, Set<UUID> wanted) {
        List<TicketTag> current = ticketTags.findAllByIdTicketId(ticketId);
        Set<UUID> kept = new HashSet<>();
        for (TicketTag tag : current) {
            if (wanted.contains(tag.getTagId())) {
                kept.add(tag.getTagId());
            } else {
                ticketTags.delete(tag);
            }
        }
        for (UUID tagId : wanted) {
            if (!kept.contains(tagId)) {
                ticketTags.save(new TicketTag(ticketId, tagId));
            }
        }
    }

    private TicketView view(Ticket ticket) {
        List<UUID> tagIds = ticketTags.findAllByIdTicketId(ticket.getId()).stream().map(TicketTag::getTagId)
                .sorted().toList();
        boolean favorite = actor.userId()
                .map(user -> favorites.existsByAppUserIdAndTicketId(user, ticket.getId()))
                .orElse(false);
        return TicketViews.ticket(ticket, tagIds, favorite);
    }

    private Instant now() {
        return Instant.now(clock).truncatedTo(ChronoUnit.MICROS);
    }

    private StatusChange change(String reason, String note) {
        return new StatusChange(ids.next(), now(), actor.name(), reason, note);
    }
}
