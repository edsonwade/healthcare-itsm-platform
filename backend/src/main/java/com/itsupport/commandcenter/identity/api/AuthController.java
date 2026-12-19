package com.itsupport.commandcenter.identity.api;

import com.itsupport.commandcenter.identity.api.dto.ChangePasswordRequest;
import com.itsupport.commandcenter.identity.api.dto.CurrentUserResponse;
import com.itsupport.commandcenter.identity.api.dto.LoginRequest;
import com.itsupport.commandcenter.identity.api.dto.TokenResponse;
import com.itsupport.commandcenter.identity.application.AuthCommandService;
import com.itsupport.commandcenter.identity.application.AuthProperties;
import com.itsupport.commandcenter.identity.application.AuthTokens;
import com.itsupport.commandcenter.identity.application.AuthenticationFailedException;
import com.itsupport.commandcenter.identity.application.CurrentUserQueryService;
import com.itsupport.commandcenter.identity.application.CurrentUserView;
import com.itsupport.commandcenter.identity.application.command.ChangePasswordCommand;
import com.itsupport.commandcenter.identity.application.command.LoginCommand;
import com.itsupport.commandcenter.identity.application.command.LogoutCommand;
import com.itsupport.commandcenter.shared.error.ForbiddenOperationException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Authentication endpoints (ADR-019, SECURITY_ARCHITECTURE.md §2).
 *
 * <p>The access token goes in the response body only; the refresh token goes in a host-only
 * {@code HttpOnly; Secure; SameSite=Strict; Path=/api/v1/auth} cookie and never in a body.
 * {@code /refresh} and {@code /logout} use that cookie, so they also require the header
 * {@code X-Requested-With: pitscc} and an {@code Origin} equal to the configured SPA origin.
 */
@RestController
@RequestMapping(AuthController.BASE_PATH)
@Tag(name = "Authentication")
public class AuthController {

    static final String BASE_PATH = "/api/v1/auth";
    static final String REFRESH_COOKIE = "pitscc_refresh";
    static final String REQUESTED_WITH_HEADER = "X-Requested-With";
    static final String REQUESTED_WITH_VALUE = "pitscc";
    static final String CSRF_DETAIL = "The request is missing the required origin or header.";

    private static final Logger LOG = LoggerFactory.getLogger(AuthController.class);
    private static final String BEARER_PREFIX = "Bearer ";

    private final AuthCommandService authCommands;
    private final CurrentUserQueryService currentUsers;
    private final AuthProperties properties;
    private final JwtDecoder jwtDecoder;
    private final Clock clock;

    public AuthController(AuthCommandService authCommands, CurrentUserQueryService currentUsers,
            AuthProperties properties, JwtDecoder jwtDecoder, Clock clock) {
        this.authCommands = authCommands;
        this.currentUsers = currentUsers;
        this.properties = properties;
        this.jwtDecoder = jwtDecoder;
        this.clock = clock;
    }

    @PostMapping("/login")
    @SecurityRequirements
    @Operation(summary = "Sign in with username and password",
            description = "Returns the access token and sets the refresh-token cookie. Five consecutive failures "
                    + "lock the account for 15 minutes; every failure gets the same 401 answer.")
    public ResponseEntity<TokenResponse> login(@Valid @RequestBody LoginRequest request) {
        AuthTokens tokens = authCommands.login(new LoginCommand(request.username(), request.password()));
        return withTokens(tokens);
    }

    @PostMapping("/refresh")
    @SecurityRequirements
    @Operation(summary = "Rotate the refresh token and get a new access token",
            description = "Needs the refresh cookie, header 'X-Requested-With: pitscc' and the SPA Origin. "
                    + "Re-using an already rotated refresh token revokes the whole token family.")
    public ResponseEntity<TokenResponse> refresh(HttpServletRequest request,
            @CookieValue(name = REFRESH_COOKIE, required = false) String refreshToken) {
        requireSameOriginCall(request);
        try {
            return withTokens(authCommands.refresh(refreshToken));
        } catch (AuthenticationFailedException failed) {
            // The cookie is useless now: drop it so the browser stops sending it.
            throw new RefreshFailedException(failed.getMessage());
        }
    }

    @PostMapping("/logout")
    @SecurityRequirements
    @Operation(summary = "Sign out",
            description = "Revokes the refresh-token family of the cookie, deny-lists the access token given in "
                    + "the Authorization header (if still valid) and clears the cookie. Always 204.")
    public ResponseEntity<Void> logout(HttpServletRequest request,
            @CookieValue(name = REFRESH_COOKIE, required = false) String refreshToken,
            @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String authorization) {
        requireSameOriginCall(request);
        authCommands.logout(new LogoutCommand(refreshToken, accessTokenRef(authorization)));
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, clearedCookie().toString())
                .cacheControl(CacheControl.noStore())
                .build();
    }

    @PostMapping("/password")
    @Operation(summary = "Change the own password (also the forced first change)",
            description = "Every earlier token of the user stops working; a fresh token pair is returned.")
    public ResponseEntity<TokenResponse> changePassword(@AuthenticationPrincipal Jwt principal,
            @Valid @RequestBody ChangePasswordRequest request) {
        AuthTokens tokens = authCommands.changePassword(new ChangePasswordCommand(userId(principal),
                request.currentPassword(), request.newPassword()));
        return withTokens(tokens);
    }

    @GetMapping("/me")
    @Operation(summary = "The signed-in user's own account")
    public ResponseEntity<CurrentUserResponse> me(@AuthenticationPrincipal Jwt principal) {
        CurrentUserView view = currentUsers.currentUser(userId(principal));
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(new CurrentUserResponse(view.id(), view.username(), view.displayName(), view.role(),
                        view.timeZone(), view.passwordChangeRequired()));
    }

    /** Same 401 for every sign-in or refresh failure; the reason is only in the security event. */
    @ExceptionHandler(AuthenticationFailedException.class)
    ResponseEntity<ProblemDetail> authenticationFailed(AuthenticationFailedException failed,
            HttpServletRequest request) {
        return unauthorized(failed.getMessage(), request).build(failed);
    }

    @ExceptionHandler(RefreshFailedException.class)
    ResponseEntity<ProblemDetail> refreshFailed(RefreshFailedException failed, HttpServletRequest request) {
        return unauthorized(failed.getMessage(), request)
                .header(HttpHeaders.SET_COOKIE, clearedCookie().toString())
                .build(failed);
    }

    private ResponseEntity<TokenResponse> withTokens(AuthTokens tokens) {
        Duration maxAge = Duration.between(clock.instant(), tokens.refreshTokenExpiresAt());
        ResponseCookie cookie = refreshCookie(tokens.refreshToken(), maxAge.isNegative() ? Duration.ZERO : maxAge);
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie.toString())
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.PRAGMA, "no-cache")
                .body(new TokenResponse(tokens.accessToken(), "Bearer", tokens.accessTokenTtlSeconds(),
                        tokens.passwordChangeRequired()));
    }

    private ResponseCookie refreshCookie(String value, Duration maxAge) {
        return ResponseCookie.from(REFRESH_COOKIE, value)
                .httpOnly(true)
                .secure(properties.refreshCookieSecure())
                .sameSite("Strict")
                .path(BASE_PATH)
                .maxAge(maxAge)
                .build();
    }

    private ResponseCookie clearedCookie() {
        return refreshCookie("", Duration.ZERO);
    }

    /**
     * CSRF guard of the cookie endpoints (ADR-019): a cross-site form or fetch cannot set the custom
     * header without a CORS preflight, and the Origin must be the SPA's own.
     */
    private void requireSameOriginCall(HttpServletRequest request) {
        String origin = request.getHeader(HttpHeaders.ORIGIN);
        String requestedWith = request.getHeader(REQUESTED_WITH_HEADER);
        if (!properties.allowedOrigin().equals(origin) || !REQUESTED_WITH_VALUE.equals(requestedWith)) {
            LOG.debug("Cookie endpoint {} refused: Origin or {} header missing or wrong", request.getRequestURI(),
                    REQUESTED_WITH_HEADER);
            throw new ForbiddenOperationException(CSRF_DETAIL);
        }
    }

    /** The caller's access token, if it is still fully valid; anything else is ignored on logout. */
    private LogoutCommand.AccessTokenRef accessTokenRef(String authorization) {
        if (authorization == null || !authorization.regionMatches(true, 0, BEARER_PREFIX, 0, BEARER_PREFIX.length())) {
            return null;
        }
        try {
            Jwt jwt = jwtDecoder.decode(authorization.substring(BEARER_PREFIX.length()).strip());
            return new LogoutCommand.AccessTokenRef(jwt.getId(), UUID.fromString(jwt.getSubject()), jwt.getExpiresAt());
        } catch (JwtException | IllegalArgumentException | NullPointerException invalid) {
            return null;
        }
    }

    private static UUID userId(Jwt principal) {
        return UUID.fromString(principal.getSubject());
    }

    private ProblemResponse unauthorized(String detail, HttpServletRequest request) {
        return new ProblemResponse(detail, request.getRequestURI());
    }

    /** Builds the 401 problem with the same fields as every other error of the API. */
    private static final class ProblemResponse {

        private final String detail;
        private final String instance;
        private final HttpHeaders headers = new HttpHeaders();

        private ProblemResponse(String detail, String instance) {
            this.detail = detail;
            this.instance = instance;
        }

        ProblemResponse header(String name, String value) {
            headers.add(name, value);
            return this;
        }

        ResponseEntity<ProblemDetail> build(RuntimeException cause) {
            ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, detail);
            problem.setType(URI.create("urn:itsupport:problem:unauthorized"));
            problem.setTitle("Unauthorized");
            problem.setInstance(URI.create(instance));
            String traceId = UUID.randomUUID().toString();
            problem.setProperty("traceId", traceId);
            LOG.debug("Authentication refused (traceId={}): {}", traceId, cause.getClass().getSimpleName());
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .headers(headers)
                    .cacheControl(CacheControl.noStore())
                    .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                    .body(problem);
        }
    }

    /** A refused refresh: same 401 as a failed sign-in, plus the cookie is cleared. */
    static final class RefreshFailedException extends RuntimeException {

        RefreshFailedException(String detail) {
            super(detail, null, false, false);
        }
    }
}
