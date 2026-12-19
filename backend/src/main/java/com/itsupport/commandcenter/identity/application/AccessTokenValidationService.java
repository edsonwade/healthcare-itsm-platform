package com.itsupport.commandcenter.identity.application;

import com.itsupport.commandcenter.identity.domain.AppUserRepository;
import com.itsupport.commandcenter.identity.domain.RevokedAccessTokenRepository;
import java.time.Clock;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Server-side revocation checks run on every request after the signature and the standard claims
 * passed (ADR-019): the user still exists, is enabled and not locked, the token version still
 * matches, and the {@code jti} is not deny-listed.
 */
@Service
@Transactional(readOnly = true)
public class AccessTokenValidationService {

    private final AppUserRepository users;
    private final RevokedAccessTokenRepository revokedAccessTokens;
    private final Clock clock;

    public AccessTokenValidationService(AppUserRepository users, RevokedAccessTokenRepository revokedAccessTokens,
            Clock clock) {
        this.users = users;
        this.revokedAccessTokens = revokedAccessTokens;
        this.clock = clock;
    }

    public boolean isStillValid(UUID userId, long tokenVersion, String jti) {
        if (userId == null || jti == null || jti.isBlank()) {
            return false;
        }
        boolean userAccepts = users.findById(userId)
                .map(user -> user.canAuthenticateAt(clock.instant()) && user.getTokenVersion() == tokenVersion)
                .orElse(false);
        return userAccepts && !revokedAccessTokens.existsById(jti);
    }
}
