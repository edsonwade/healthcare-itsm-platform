package com.itsupport.commandcenter.sla.domain;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SlaPolicyRepository extends JpaRepository<SlaPolicy, UUID> {

    /** Active versions of a priority, one per calendar at most. */
    List<SlaPolicy> findByPriorityIdAndActiveTrue(UUID priorityId);

    /** Every version of a priority, newest first. */
    List<SlaPolicy> findByPriorityIdOrderByEffectiveFromDescIdDesc(UUID priorityId);
}
