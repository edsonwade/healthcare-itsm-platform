package com.itsupport.commandcenter.sla.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SlaTrackingRepository extends JpaRepository<SlaTracking, UUID> {

    Optional<SlaTracking> findByCycleId(UUID cycleId);

    /** The open cycle of a ticket: a ticket has at most one open resolution cycle. */
    Optional<SlaTracking> findFirstByTicketIdAndResolvedAtIsNull(UUID ticketId);

    /** Every cycle of a ticket, oldest first (previous SLA performance after reopening). */
    List<SlaTracking> findByTicketIdOrderByCycleStartedAtAsc(UUID ticketId);

    /** Open cycles, for periodic re-evaluation. */
    List<SlaTracking> findByResolvedAtIsNull();
}
