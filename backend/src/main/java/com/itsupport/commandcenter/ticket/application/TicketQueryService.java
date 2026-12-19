package com.itsupport.commandcenter.ticket.application;

import com.itsupport.commandcenter.shared.error.NotFoundException;
import com.itsupport.commandcenter.ticket.application.query.TicketSearchQuery;
import com.itsupport.commandcenter.ticket.domain.Favorite;
import com.itsupport.commandcenter.ticket.domain.FavoriteRepository;
import com.itsupport.commandcenter.ticket.domain.Ticket;
import com.itsupport.commandcenter.ticket.domain.TicketCommentRepository;
import com.itsupport.commandcenter.ticket.domain.TicketRepository;
import com.itsupport.commandcenter.ticket.domain.TicketStatusHistoryRepository;
import com.itsupport.commandcenter.ticket.domain.TicketTag;
import com.itsupport.commandcenter.ticket.domain.TicketTagRepository;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Reads of tickets for the API and for other modules (investigation, resolution, sla, ...). */
@Service
@Transactional(readOnly = true)
public class TicketQueryService {

    private final TicketRepository tickets;
    private final TicketStatusHistoryRepository history;
    private final TicketTagRepository ticketTags;
    private final TicketCommentRepository comments;
    private final FavoriteRepository favorites;
    private final CurrentActor actor;

    public TicketQueryService(TicketRepository tickets, TicketStatusHistoryRepository history,
            TicketTagRepository ticketTags, TicketCommentRepository comments, FavoriteRepository favorites,
            CurrentActor actor) {
        this.tickets = tickets;
        this.history = history;
        this.ticketTags = ticketTags;
        this.comments = comments;
        this.favorites = favorites;
        this.actor = actor;
    }

    /** One ticket with its tags and whether the signed-in user marked it as favorite. */
    public TicketView ticket(UUID id) {
        Ticket ticket = tickets.findById(id).orElseThrow(() -> NotFoundException.of("Ticket", id));
        List<UUID> tagIds = ticketTags.findAllByIdTicketId(id).stream().map(TicketTag::getTagId).sorted().toList();
        boolean favorite = actor.userId().map(user -> favorites.existsByAppUserIdAndTicketId(user, id)).orElse(false);
        return TicketViews.ticket(ticket, tagIds, favorite);
    }

    /**
     * One page of the ticket list. The caller restricts the sort properties to the ones the list
     * offers; filters are bound parameters.
     */
    public Page<TicketSummaryView> search(TicketSearchQuery query, Pageable pageable) {
        Optional<UUID> user = actor.userId();
        Page<Ticket> page = tickets.findAll(TicketSpecifications.matching(query, user.orElse(null)), pageable);
        Set<UUID> favoriteIds = user.filter(id -> !page.isEmpty())
                .map(id -> favorites.findAllByAppUserIdAndTicketIdIn(id,
                        page.getContent().stream().map(Ticket::getId).toList()))
                .orElse(List.of())
                .stream().map(Favorite::getTicketId).collect(Collectors.toSet());
        return page.map(ticket -> TicketViews.summary(ticket, favoriteIds.contains(ticket.getId())));
    }

    /** The ticket's comments, oldest first. */
    public List<TicketCommentView> comments(UUID ticketId) {
        if (!tickets.existsById(ticketId)) {
            throw NotFoundException.of("Ticket", ticketId);
        }
        return comments.findAllByTicketIdOrderByCreatedAtAscIdAsc(ticketId).stream()
                .map(TicketViews::comment)
                .toList();
    }

    /** The registration row first, then one row per transition, oldest first. */
    public List<TicketStatusHistoryView> statusHistory(UUID ticketId) {
        if (!tickets.existsById(ticketId)) {
            throw NotFoundException.of("Ticket", ticketId);
        }
        return history.findAllByTicketIdOrderByChangedAtAscIdAsc(ticketId).stream()
                .map(TicketViews::history)
                .toList();
    }
}
