package com.itsupport.commandcenter.importexport.api.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** What statuses of the file stand for. */
public record MapStatusesRequest(@NotEmpty @Size(max = 100) List<@NotNull @Valid Meaning> mappings) {

    /** {@code fileStatus} as the file has it; {@code status} is a ticket status other than ARCHIVED. */
    public record Meaning(@NotBlank String fileStatus, @NotBlank String status) {
    }

    public Map<String, String> meanings() {
        Map<String, String> meanings = new LinkedHashMap<>();
        mappings.forEach(meaning -> meanings.put(meaning.fileStatus(), meaning.status()));
        return meanings;
    }
}
