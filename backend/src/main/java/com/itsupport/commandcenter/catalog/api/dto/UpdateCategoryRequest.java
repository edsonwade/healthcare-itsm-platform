package com.itsupport.commandcenter.catalog.api.dto;

import com.itsupport.commandcenter.catalog.application.command.UpdateCategoryCommand;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/** Full replacement of the editable fields; {@code version} is the one last read. The parent cannot change. */
public record UpdateCategoryRequest(
        @NotBlank @Size(max = 100) String name,
        @Size(max = 500) String description,
        @NotNull @PositiveOrZero Integer sortOrder,
        @NotNull Boolean active,
        @NotNull @PositiveOrZero Long version) {

    public UpdateCategoryCommand toCommand(UUID id) {
        return new UpdateCategoryCommand(id, name, description, sortOrder, active, version);
    }
}
