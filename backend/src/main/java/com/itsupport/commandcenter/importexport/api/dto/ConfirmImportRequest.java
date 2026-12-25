package com.itsupport.commandcenter.importexport.api.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/** The explicit choice for tickets that already exist; there is no default. */
public record ConfirmImportRequest(
        @NotNull @Pattern(regexp = "SKIP|UPDATE", message = "must be SKIP or UPDATE") String duplicateStrategy) {
}
