package com.itsupport.commandcenter.catalog.domain;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CategoryRepository extends JpaRepository<Category, UUID> {

    List<Category> findAllByOrderBySortOrderAscNameAsc();

    boolean existsByParentId(UUID parentId);

    /** Name already used by another top-level category (case-insensitive). */
    boolean existsByParentIdIsNullAndNameIgnoreCaseAndIdNot(String name, UUID excludedId);

    /** Name already used by another subcategory of {@code parentId} (case-insensitive). */
    boolean existsByParentIdAndNameIgnoreCaseAndIdNot(UUID parentId, String name, UUID excludedId);
}
