package com.itsupport.commandcenter.identity.api.dto;

import java.util.UUID;

/** {@code GET /api/v1/auth/me}. */
public record CurrentUserResponse(UUID id, String username, String displayName, String role, String timeZone,
        boolean passwordChangeRequired) {
}
