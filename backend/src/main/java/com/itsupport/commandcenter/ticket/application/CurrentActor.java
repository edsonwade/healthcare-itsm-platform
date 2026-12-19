package com.itsupport.commandcenter.ticket.application;

import com.itsupport.commandcenter.shared.error.ForbiddenOperationException;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.AuditorAware;
import org.springframework.stereotype.Component;

/**
 * The signed-in user as the ticket module records it: the same value JPA auditing writes to
 * {@code created_by}/{@code updated_by} (the access token's {@code sub}, the app user id), or
 * {@code system} outside a request.
 */
@Component
public class CurrentActor {

    static final String SYSTEM = "system";

    private final AuditorAware<String> auditor;

    public CurrentActor(AuditorAware<String> auditor) {
        this.auditor = auditor;
    }

    /** The actor name for history rows and authorship checks. */
    public String name() {
        return auditor.getCurrentAuditor().orElse(SYSTEM);
    }

    /** The signed-in app user's id, empty outside a signed-in request. */
    public Optional<UUID> userId() {
        try {
            return Optional.of(UUID.fromString(name()));
        } catch (IllegalArgumentException notAUser) {
            return Optional.empty();
        }
    }

    /** The signed-in app user's id, for per-user data such as favorites. */
    public UUID requireUserId() {
        return userId().orElseThrow(() -> new ForbiddenOperationException("Sign in to keep favorites."));
    }
}
