package com.itsupport.commandcenter.investigation.domain;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

/** Sessions are history: the repository offers no delete (DATABASE_ARCHITECTURE.md §9). */
public interface InvestigationSessionRepository extends Repository<InvestigationSession, UUID> {

    InvestigationSession saveAndFlush(InvestigationSession session);

    void flush();

    /** The user's running interval, on any investigation. */
    Optional<InvestigationSession> findByAppUserIdAndStoppedAtIsNull(UUID appUserId);

    /** The user's running interval on one investigation. */
    Optional<InvestigationSession> findByInvestigationIdAndAppUserIdAndStoppedAtIsNull(UUID investigationId,
            UUID appUserId);

    /** Running intervals of an investigation, of every user. */
    List<InvestigationSession> findAllByInvestigationIdAndStoppedAtIsNull(UUID investigationId);

    /** Oldest first. */
    List<InvestigationSession> findAllByInvestigationIdOrderByStartedAtAscIdAsc(UUID investigationId);

    /** Oldest first, for several investigations at once. */
    List<InvestigationSession> findAllByInvestigationIdInOrderByStartedAtAscIdAsc(Collection<UUID> investigationIds);
}
