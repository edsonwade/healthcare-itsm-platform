package com.itsupport.commandcenter.catalog.api.dto;

import com.itsupport.commandcenter.catalog.application.command.UpdateTagCommand;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/** Full replacement of the tag; {@code version} is the one last read. */
public record UpdateTagRequest(
        @NotBlank @Size(max = 50) String name,
        @Pattern(regexp = TagRequests.COLOR_TOKEN, message = TagRequests.COLOR_TOKEN_MESSAGE) String colorToken,
        @NotNull @PositiveOrZero Long version) {

    public UpdateTagCommand toCommand(UUID id) {
        return new UpdateTagCommand(id, name, colorToken, version);
    }
}
