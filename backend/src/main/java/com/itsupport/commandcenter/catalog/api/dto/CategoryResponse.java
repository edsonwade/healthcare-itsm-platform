package com.itsupport.commandcenter.catalog.api.dto;

import com.itsupport.commandcenter.catalog.application.CategoryView;
import java.util.List;
import java.util.UUID;

/** A category with its subcategories, or a subcategory ({@code parentId} set, no subcategories). */
public record CategoryResponse(UUID id, UUID parentId, String name, String description, boolean active,
        int sortOrder, long version, List<CategoryResponse> subcategories) {

    public static CategoryResponse from(CategoryView view) {
        return new CategoryResponse(view.id(), view.parentId(), view.name(), view.description(), view.active(),
                view.sortOrder(), view.version(), view.subcategories().stream().map(CategoryResponse::from).toList());
    }
}
