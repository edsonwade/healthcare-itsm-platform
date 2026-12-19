package com.itsupport.commandcenter.identity.application;

import java.util.UUID;

/** What the signed-in user may know about their own account ({@code GET /auth/me}). */
public record CurrentUserView(UUID id, String username, String displayName, String role, String timeZone,
        boolean passwordChangeRequired) {
}
