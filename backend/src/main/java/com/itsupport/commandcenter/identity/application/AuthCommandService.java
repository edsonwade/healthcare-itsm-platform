package com.itsupport.commandcenter.identity.application;

import com.itsupport.commandcenter.identity.application.AccessTokenIssuer.AccessTokenClaims;
import com.itsupport.commandcenter.identity.application.command.ChangePasswordCommand;
import com.itsupport.commandcenter.identity.application.command.LoginCommand;
import com.itsupport.commandcenter.identity.application.command.LogoutCommand;
import com.itsupport.commandcenter.identity.domain.AppUser;
import com.itsupport.commandcenter.identity.domain.AppUserRepository;
import com.itsupport.commandcenter.identity.domain.RefreshToken;
import com.itsupport.commandcenter.identity.domain.RefreshTokenRepository;
import com.itsupport.commandcenter.identity.domain.RevokeReason;
import com.itsupport.commandcenter.identity.domain.RevokedAccessToken;
import com.itsupport.commandcenter.identity.domain.RevokedAccessTokenRepository;
import com.itsupport.commandcenter.identity.domain.TokenHashing;
import com.itsupport.commandcenter.shared.error.NotFoundException;
import com.itsupport.commandcenter.shared.id.UuidGenerator;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sign-in, token refresh, sign-out and password change (ADR-019, SECURITY_ARCHITECTURE.md §2).
 *
 * <p>Failures that must still be saved (failed-login counter, lockout, family revocation on reuse)
 * throw {@link AuthenticationFailedException}, which does not roll the transaction back.
 */
@Service
@Transactional(noRollbackFor = AuthenticationFailedException.class)
public class AuthCommandService {

    private static final Logger LOG = LoggerFactory.getLogger(AuthCommandService.class);

    /** Longest refresh-token value accepted from a cookie (ours are 43 characters). */
    private static final int MAX_REFRESH_TOKEN_LENGTH = 128;

    private final AppUserRepository users;
    private final RefreshTokenRepository refreshTokens;
    private final RevokedAccessTokenRepository revokedAccessTokens;
    private final PasswordEncoder passwordEncoder;
    private final PasswordCommandService passwordCommands;
    private final AccessTokenIssuer accessTokenIssuer;
    private final UuidGenerator ids;
    private final Clock clock;
    private final AuthProperties properties;
    private final ApplicationEventPublisher events;
    /** Verified when the username is unknown, so the response time does not reveal it. */
    private final String timingDecoyHash;

    public AuthCommandService(AppUserRepository users, RefreshTokenRepository refreshTokens,
            RevokedAccessTokenRepository revokedAccessTokens, PasswordEncoder passwordEncoder,
            PasswordCommandService passwordCommands, AccessTokenIssuer accessTokenIssuer, UuidGenerator ids, Clock clock,
            AuthProperties properties, ApplicationEventPublisher events) {
        this.users = users;
        this.refreshTokens = refreshTokens;
        this.revokedAccessTokens = revokedAccessTokens;
        this.passwordEncoder = passwordEncoder;
        this.passwordCommands = passwordCommands;
        this.accessTokenIssuer = accessTokenIssuer;
        this.ids = ids;
        this.clock = clock;
        this.properties = properties;
        this.events = events;
        this.timingDecoyHash = passwordEncoder.encode(TokenHashing.newRawToken());
    }

    /**
     * Username and password sign-in. Five consecutive failures lock the account for 15 minutes
     * (configurable); a locked, disabled or unknown account gets the same answer as a wrong password.
     */
    public AuthTokens login(LoginCommand command) {
        Instant now = now();
        String username = normalizedOrNull(command.username());
        String password = command.password() == null ? "" : command.password();
        Optional<AppUser> found = username == null ? Optional.empty() : users.findByUsername(username);
        if (found.isEmpty()) {
            passwordEncoder.matches(password, timingDecoyHash);
            publish(SecurityEvent.Type.LOGIN_FAILED, null, username, now);
            throw new AuthenticationFailedException(AuthenticationFailedException.LOGIN_DETAIL);
        }
        AppUser user = found.get();
        if (!user.canAuthenticateAt(now)) {
            // Locked or disabled: the attempt does not extend the lock and the password is not checked.
            passwordEncoder.matches(password, timingDecoyHash);
            publish(SecurityEvent.Type.LOGIN_FAILED, user.getId(), username, now);
            throw new AuthenticationFailedException(AuthenticationFailedException.LOGIN_DETAIL);
        }
        if (!passwordEncoder.matches(password, user.getPasswordHash())) {
            AuthProperties.Lockout lockout = properties.lockout();
            boolean locked = user.recordFailedLogin(now, lockout.maxAttempts(), lockout.duration());
            publish(SecurityEvent.Type.LOGIN_FAILED, user.getId(), username, now);
            if (locked) {
                LOG.warn("Account locked after {} failed sign-ins (user {})", lockout.maxAttempts(), user.getId());
                publish(SecurityEvent.Type.ACCOUNT_LOCKED, user.getId(), username, now);
            }
            throw new AuthenticationFailedException(AuthenticationFailedException.LOGIN_DETAIL);
        }
        user.recordSuccessfulLogin(now);
        if (passwordEncoder.upgradeEncoding(user.getPasswordHash())) {
            user.upgradePasswordHash(passwordEncoder.encode(password));
        }
        publish(SecurityEvent.Type.LOGIN_SUCCEEDED, user.getId(), username, now);
        return issueTokens(user, startFamily(user, now), now);
    }

    /**
     * Rotates the refresh token from the cookie and issues a new access token. Presenting a token
     * that was already rotated is treated as theft: the whole family is revoked and every access
     * token of the user stops working (token version incremented).
     */
    public AuthTokens refresh(String rawRefreshToken) {
        Instant now = now();
        RefreshToken current = findRefreshToken(rawRefreshToken)
                .orElseThrow(() -> new AuthenticationFailedException(AuthenticationFailedException.REFRESH_DETAIL));
        if (!current.isActive(now)) {
            if (current.getRevokeReason() == RevokeReason.ROTATED) {
                revokeFamily(current.getFamilyId(), now, RevokeReason.REUSE_DETECTED);
                users.findById(current.getAppUserId()).ifPresent(AppUser::revokeAllTokens);
                LOG.warn("Refresh token reuse detected; token family revoked (user {})", current.getAppUserId());
                publish(SecurityEvent.Type.REFRESH_TOKEN_REUSE_DETECTED, current.getAppUserId(), null, now);
            }
            throw new AuthenticationFailedException(AuthenticationFailedException.REFRESH_DETAIL);
        }
        AppUser user = users.findById(current.getAppUserId())
                .orElseThrow(() -> new AuthenticationFailedException(AuthenticationFailedException.REFRESH_DETAIL));
        if (!user.isEnabled()) {
            revokeFamily(current.getFamilyId(), now, RevokeReason.USER_DISABLED);
            throw new AuthenticationFailedException(AuthenticationFailedException.REFRESH_DETAIL);
        }
        if (user.isLockedAt(now)) {
            throw new AuthenticationFailedException(AuthenticationFailedException.REFRESH_DETAIL);
        }
        String raw = TokenHashing.newRawToken();
        RefreshToken successor = current.rotate(ids.next(), TokenHashing.sha256Hex(raw), now,
                properties.jwt().refreshIdleTtl());
        refreshTokens.save(successor);
        publish(SecurityEvent.Type.TOKEN_REFRESHED, user.getId(), null, now);
        return issueTokens(user, new IssuedRefreshToken(raw, successor.getExpiresAt()), now);
    }

    /**
     * Sign-out: revokes the refresh-token family of the cookie and deny-lists the caller's access
     * token until it expires. Idempotent; unknown or foreign tokens are ignored.
     */
    public void logout(LogoutCommand command) {
        Instant now = now();
        LogoutCommand.AccessTokenRef access = command.accessToken();
        UUID userId = access == null ? null : access.userId();
        Optional<RefreshToken> refresh = findRefreshToken(command.refreshToken());
        if (refresh.isPresent() && (userId == null || userId.equals(refresh.get().getAppUserId()))) {
            revokeFamily(refresh.get().getFamilyId(), now, RevokeReason.LOGOUT);
            userId = refresh.get().getAppUserId();
        }
        if (access != null && access.expiresAt() != null && access.expiresAt().isAfter(now)
                && access.jti() != null && !revokedAccessTokens.existsById(access.jti())) {
            revokedAccessTokens.save(new RevokedAccessToken(access.jti(), access.userId(), now, access.expiresAt()));
        }
        if (userId != null) {
            publish(SecurityEvent.Type.LOGGED_OUT, userId, null, now);
        }
    }

    /**
     * Password change (also the forced first change). Every earlier token of the user stops working;
     * the caller gets a fresh token pair so the current browser stays signed in.
     */
    public AuthTokens changePassword(ChangePasswordCommand command) {
        passwordCommands.changePassword(command);
        Instant now = now();
        AppUser user = users.findById(command.userId()).orElseThrow(() -> new NotFoundException("User not found."));
        for (RefreshToken token : refreshTokens.findByAppUserIdAndRevokedAtIsNull(user.getId())) {
            token.revoke(now, RevokeReason.PASSWORD_CHANGED);
        }
        publish(SecurityEvent.Type.PASSWORD_CHANGED, user.getId(), null, now);
        return issueTokens(user, startFamily(user, now), now);
    }

    private IssuedRefreshToken startFamily(AppUser user, Instant now) {
        String raw = TokenHashing.newRawToken();
        RefreshToken token = RefreshToken.issue(ids.next(), user.getId(), ids.next(), TokenHashing.sha256Hex(raw), now,
                properties.jwt().refreshTtl(), properties.jwt().refreshIdleTtl());
        refreshTokens.save(token);
        return new IssuedRefreshToken(raw, token.getExpiresAt());
    }

    private AuthTokens issueTokens(AppUser user, IssuedRefreshToken refresh, Instant now) {
        Instant expiresAt = now.plus(properties.jwt().accessTtl());
        String accessToken = accessTokenIssuer.issue(new AccessTokenClaims(UUID.randomUUID().toString(), user.getId(),
                user.getRole().name(), user.getTokenVersion(), user.isPasswordChangeRequired(), now, expiresAt));
        return new AuthTokens(accessToken, expiresAt, properties.jwt().accessTtl().toSeconds(), refresh.raw(),
                refresh.expiresAt(), user.isPasswordChangeRequired());
    }

    private void revokeFamily(UUID familyId, Instant now, RevokeReason reason) {
        for (RefreshToken token : refreshTokens.findByFamilyId(familyId)) {
            token.revoke(now, reason);
        }
    }

    private Optional<RefreshToken> findRefreshToken(String raw) {
        if (raw == null || raw.isBlank() || raw.length() > MAX_REFRESH_TOKEN_LENGTH) {
            return Optional.empty();
        }
        return refreshTokens.findByTokenHash(TokenHashing.sha256Hex(raw));
    }

    private static String normalizedOrNull(String username) {
        if (username == null || username.isBlank()) {
            return null;
        }
        return AppUser.normalizeUsername(username);
    }

    /** JWT times have second precision; stored times keep microseconds (both vendors). */
    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.SECONDS);
    }

    private void publish(SecurityEvent.Type type, UUID userId, String username, Instant at) {
        events.publishEvent(new SecurityEvent(type, userId, username, at));
    }

    private record IssuedRefreshToken(String raw, Instant expiresAt) {
    }
}
