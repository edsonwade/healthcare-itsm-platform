package com.itsupport.commandcenter.catalog.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

/** Read-only access to the fixed priorities: the interface exposes no save or delete. */
public interface PriorityRepository extends Repository<Priority, UUID> {

    List<Priority> findAllByOrderBySortOrderAsc();

    Optional<Priority> findByCode(String code);
}
