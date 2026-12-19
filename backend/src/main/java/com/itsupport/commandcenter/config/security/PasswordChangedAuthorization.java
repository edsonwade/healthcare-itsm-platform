package com.itsupport.commandcenter.config.security;

import com.itsupport.commandcenter.identity.infrastructure.JwtAccessTokenIssuer;
import java.util.function.Supplier;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;

/**
 * Grants a request only to a token whose {@code pwd_change_required} claim is false
 * (SECURITY_ARCHITECTURE.md §2: until the forced change, only {@code /auth/password},
 * {@code /auth/me} and {@code /auth/logout} are reachable).
 */
final class PasswordChangedAuthorization implements AuthorizationManager<RequestAuthorizationContext> {

    @Override
    public AuthorizationDecision check(Supplier<Authentication> authentication, RequestAuthorizationContext context) {
        Authentication current = authentication.get();
        boolean granted = current instanceof JwtAuthenticationToken token && token.isAuthenticated()
                && !passwordChangeRequired(token.getToken());
        return new AuthorizationDecision(granted);
    }

    /** True when the current request carries a token that still requires the password change. */
    static boolean isPasswordChangePending() {
        return SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken token
                && passwordChangeRequired(token.getToken());
    }

    private static boolean passwordChangeRequired(Jwt jwt) {
        return !Boolean.FALSE.equals(jwt.getClaim(JwtAccessTokenIssuer.CLAIM_PWD_CHANGE_REQUIRED));
    }
}
