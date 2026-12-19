package com.itsupport.commandcenter.identity.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** {@code POST /api/v1/auth/password}. The policy itself is checked in the application layer. */
public record ChangePasswordRequest(
        @NotBlank @Size(max = 256) String currentPassword,
        @NotBlank @Size(max = 256) String newPassword) {

    @Override
    public String toString() {
        return "ChangePasswordRequest[<hidden>]";
    }
}
