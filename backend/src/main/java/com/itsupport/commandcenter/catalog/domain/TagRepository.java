package com.itsupport.commandcenter.catalog.domain;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TagRepository extends JpaRepository<Tag, UUID> {

    List<Tag> findAllByOrderByNameAsc();

    /** Name already used by another tag (case-insensitive). */
    boolean existsByNameIgnoreCaseAndIdNot(String name, UUID excludedId);
}
