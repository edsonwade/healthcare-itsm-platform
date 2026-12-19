package com.itsupport.commandcenter.catalog.application;

import com.itsupport.commandcenter.catalog.domain.Category;
import com.itsupport.commandcenter.catalog.domain.Priority;
import com.itsupport.commandcenter.catalog.domain.Tag;
import java.util.List;

/** Entity to view mapping, shared by the query and command services of the module. */
final class CatalogViews {

    private CatalogViews() {
    }

    static PriorityView priority(Priority priority) {
        return new PriorityView(priority.getId(), priority.getCode(), priority.getLabel(), priority.getLevelName(),
                priority.getColorToken(), priority.getSortOrder());
    }

    static CategoryView category(Category category, List<CategoryView> subcategories) {
        return new CategoryView(category.getId(), category.getParentId(), category.getName(),
                category.getDescription(), category.isActive(), category.getSortOrder(), version(category.getVersion()),
                subcategories);
    }

    static CategoryView category(Category category) {
        return category(category, List.of());
    }

    static TagView tag(Tag tag) {
        return new TagView(tag.getId(), tag.getName(), tag.getColorToken(), version(tag.getVersion()));
    }

    /** A new entity has no version until the insert is flushed; the inserted row starts at 0. */
    private static long version(Long version) {
        return version == null ? 0L : version;
    }
}
