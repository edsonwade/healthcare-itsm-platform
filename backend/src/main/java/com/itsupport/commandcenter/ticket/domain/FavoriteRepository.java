package com.itsupport.commandcenter.ticket.domain;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FavoriteRepository extends JpaRepository<Favorite, UUID> {

    Optional<Favorite> findByAppUserIdAndTicketId(UUID appUserId, UUID ticketId);

    boolean existsByAppUserIdAndTicketId(UUID appUserId, UUID ticketId);

    List<Favorite> findAllByAppUserIdAndTicketIdIn(UUID appUserId, Collection<UUID> ticketIds);
}
