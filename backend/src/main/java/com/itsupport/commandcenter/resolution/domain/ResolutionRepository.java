package com.itsupport.commandcenter.resolution.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

/**
 * Resolutions are never updated or deleted: the repository can only insert and read (no
 * {@code delete*}, no {@code save} of a loaded row; the entity is immutable anyway).
 */
public interface ResolutionRepository extends Repository<Resolution, UUID> {

    Resolution saveAndFlush(Resolution resolution);

    Optional<Resolution> findById(UUID id);

    /** The row that supersedes {@code id}, if it was corrected. */
    Optional<Resolution> findBySupersedesId(UUID id);

    /** Oldest first; ids are time-ordered, so they break ties between equal instants. */
    List<Resolution> findAllByTicketIdOrderByCreatedAtAscIdAsc(UUID ticketId);
}
