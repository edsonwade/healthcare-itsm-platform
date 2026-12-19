package com.itsupport.commandcenter.catalog.application;

import java.util.List;
import java.util.UUID;

/**
 * A category or subcategory. {@code subcategories} is filled for a top-level category (ordered by
 * sort order, then name) and always empty for a subcategory.
 */
public record CategoryView(UUID id, UUID parentId, String name, String description, boolean active, int sortOrder,
        long version, List<CategoryView> subcategories) {

    public CategoryView {
        subcategories = List.copyOf(subcategories);
    }
}
