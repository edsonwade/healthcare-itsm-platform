package com.itsupport.commandcenter.catalog.api.dto;

import com.itsupport.commandcenter.catalog.application.command.CreateCategoryCommand;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/** Without {@code parentId} a top-level category; with it, a subcategory of that category. */
public record CreateCategoryRequest(
        UUID parentId,
        @NotBlank @Size(max = 100) String name,
        @Size(max = 500) String description,
        @PositiveOrZero Integer sortOrder) {

    public CreateCategoryCommand toCommand() {
        return new CreateCategoryCommand(parentId, name, description, sortOrder == null ? 0 : sortOrder);
    }
}
