package com.itsupport.commandcenter.identity.application;

import com.itsupport.commandcenter.identity.domain.AppUserRepository;
import com.itsupport.commandcenter.shared.error.NotFoundException;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The signed-in user's own account ({@code GET /auth/me}). */
@Service
@Transactional(readOnly = true)
public class CurrentUserQueryService {

    private final AppUserRepository users;

    public CurrentUserQueryService(AppUserRepository users) {
        this.users = users;
    }

    public CurrentUserView currentUser(UUID userId) {
        return users.findById(userId)
                .map(user -> new CurrentUserView(user.getId(), user.getUsername(), user.getDisplayName(),
                        user.getRole().name(), user.getTimeZone(), user.isPasswordChangeRequired()))
                .orElseThrow(() -> new NotFoundException("User not found."));
    }
}
