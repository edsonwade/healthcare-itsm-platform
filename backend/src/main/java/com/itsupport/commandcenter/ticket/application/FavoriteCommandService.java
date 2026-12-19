package com.itsupport.commandcenter.ticket.application;

import com.itsupport.commandcenter.shared.error.NotFoundException;
import com.itsupport.commandcenter.shared.id.UuidGenerator;
import com.itsupport.commandcenter.ticket.domain.Favorite;
import com.itsupport.commandcenter.ticket.domain.FavoriteRepository;
import com.itsupport.commandcenter.ticket.domain.TicketRepository;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The signed-in user's favorite tickets. Both operations are idempotent. */
@Service
@Transactional
@PreAuthorize("hasAnyRole('OWNER', 'ANALYST')")
public class FavoriteCommandService {

    private final TicketRepository tickets;
    private final FavoriteRepository favorites;
    private final UuidGenerator ids;
    private final CurrentActor actor;

    public FavoriteCommandService(TicketRepository tickets, FavoriteRepository favorites, UuidGenerator ids,
            CurrentActor actor) {
        this.tickets = tickets;
        this.favorites = favorites;
        this.ids = ids;
        this.actor = actor;
    }

    public void markFavorite(UUID ticketId) {
        if (!tickets.existsById(ticketId)) {
            throw NotFoundException.of("Ticket", ticketId);
        }
        UUID user = actor.requireUserId();
        if (!favorites.existsByAppUserIdAndTicketId(user, ticketId)) {
            favorites.saveAndFlush(Favorite.ofTicket(ids.next(), user, ticketId));
        }
    }

    public void unmarkFavorite(UUID ticketId) {
        if (!tickets.existsById(ticketId)) {
            throw NotFoundException.of("Ticket", ticketId);
        }
        favorites.findByAppUserIdAndTicketId(actor.requireUserId(), ticketId).ifPresent(favorites::delete);
    }
}
