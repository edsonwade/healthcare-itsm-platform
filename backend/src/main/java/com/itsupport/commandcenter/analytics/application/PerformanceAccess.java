package com.itsupport.commandcenter.analytics.application;

import com.itsupport.commandcenter.analytics.application.port.PerformanceReadPort;
import com.itsupport.commandcenter.identity.application.CurrentUserView;
import com.itsupport.commandcenter.shared.error.ForbiddenOperationException;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Whose performance a user may read (SECURITY_ARCHITECTURE.md §3): the owner everyone's, an analyst
 * only their own, a viewer none.
 */
@Component
class PerformanceAccess {

    private final PerformanceReadPort reads;

    PerformanceAccess(PerformanceReadPort reads) {
        this.reads = reads;
    }

    /**
     * The analyst to report on.
     *
     * @param requested {@code null} for "whatever I may see"
     * @return {@code null} for everyone, which only the owner gets
     */
    UUID analystFor(CurrentUserView user, UUID requested) {
        return switch (user.role()) {
            case "OWNER" -> requested;
            case "ANALYST" -> {
                UUID own = reads.analystOfUser(user.id()).orElseThrow(() ->
                        new ForbiddenOperationException("Your account is not linked to an analyst."));
                if (requested != null && !requested.equals(own)) {
                    throw new ForbiddenOperationException("You may only read your own performance.");
                }
                yield own;
            }
            default -> throw new ForbiddenOperationException("You are not allowed to read performance figures.");
        };
    }
}
