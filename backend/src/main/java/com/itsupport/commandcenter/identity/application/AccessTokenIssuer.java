package com.itsupport.commandcenter.identity.application;

import com.itsupport.commandcenter.shared.error.InvalidArgumentException;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Port: signs an access token (ADR-019). Implemented in {@code identity.infrastructure} with the
 * ES256 JWT encoder; the application layer never sees keys or the JOSE library.
 */
public interface AccessTokenIssuer {

    /** Returns the compact serialized, signed token. */
    String issue(AccessTokenClaims claims);

    /**
     * Claims of one access token. Contains no personal data: the subject is the user id.
     *
     * @param jti                    unique token id (deny-list key on logout)
     * @param subject                app user id
     * @param role                   role name ({@code OWNER}, {@code ANALYST}, {@code VIEWER})
     * @param tokenVersion           {@code app_users.token_version} at issue time (claim {@code tv})
     * @param passwordChangeRequired claim {@code pwd_change_required}
     */
    record AccessTokenClaims(String jti, UUID subject, String role, long tokenVersion, boolean passwordChangeRequired,
            Instant issuedAt, Instant expiresAt) {

        public AccessTokenClaims {
            Objects.requireNonNull(jti, "jti");
            Objects.requireNonNull(subject, "subject");
            Objects.requireNonNull(role, "role");
            Objects.requireNonNull(issuedAt, "issuedAt");
            Objects.requireNonNull(expiresAt, "expiresAt");
            if (!expiresAt.isAfter(issuedAt)) {
                throw new InvalidArgumentException("session.expiry.order");
            }
        }
    }
}
