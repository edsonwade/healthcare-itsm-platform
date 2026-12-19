package com.itsupport.commandcenter.catalog.api.dto;

import com.itsupport.commandcenter.catalog.application.command.CreateTagCommand;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateTagRequest(
        @NotBlank @Size(max = 50) String name,
        @Pattern(regexp = TagRequests.COLOR_TOKEN, message = TagRequests.COLOR_TOKEN_MESSAGE) String colorToken) {

    public CreateTagCommand toCommand() {
        return new CreateTagCommand(name, colorToken);
    }
}
