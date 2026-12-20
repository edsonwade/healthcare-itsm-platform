package com.itsupport.commandcenter.realtime.api;

import com.itsupport.commandcenter.realtime.application.ServerEventHub;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * The server-sent event stream (ADR-006, ADR-019).
 *
 * <p>The SPA opens it with {@code fetch} streaming and the {@code Authorization: Bearer} header; the
 * filter chain authenticates it like any other {@code GET /api/**} (missing, expired, revoked or
 * query-string tokens get 401 before this method runs). The emitter times out exactly when the
 * access token expires and is then completed normally; the client reconnects with a fresh token.
 */
@RestController
@RequestMapping("/api/v1/stream")
@Tag(name = "Real time")
public class StreamController {

    /** Hint to the client: reconnect after 3 s when the stream drops. */
    static final long RECONNECT_MILLIS = 3_000;
    static final String CONNECTED = "connected";

    private final ServerEventHub hub;
    private final Clock clock;

    public StreamController(ServerEventHub hub, Clock clock) {
        this.hub = hub;
        this.clock = clock;
    }

    @GetMapping(produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @Operation(summary = "Open the event stream", description = "Server-sent events: ticket.created, "
            + "ticket.updated, ticket.status-changed, each {id, type, ticketId, payload, occurredAt} as JSON data, "
            + "sent only after the change was committed. A ':heartbeat' comment every 25 s. The stream ends "
            + "when the access token expires; reconnect with a fresh Bearer token. Never send the token in the URL.")
    @ApiResponse(responseCode = "200", description = "text/event-stream until the access token expires")
    @ApiResponse(responseCode = "401", description = "Missing, invalid, expired or revoked access token")
    @ApiResponse(responseCode = "403", description = "Password change pending")
    public SseEmitter stream(@AuthenticationPrincipal Jwt token) throws IOException {
        Instant expiresAt = token.getExpiresAt();
        long remaining = Math.max(1, Duration.between(clock.instant(), expiresAt).toMillis());
        SseEmitter emitter = new SseEmitter(remaining);
        SseEventSink sink = new SseEventSink(emitter);
        emitter.onCompletion(() -> hub.unsubscribe(sink));
        emitter.onError(failure -> hub.unsubscribe(sink));
        emitter.onTimeout(() -> {
            hub.unsubscribe(sink);
            emitter.complete();
        });
        // A first line straight away, so the client knows the stream is open.
        emitter.send(SseEmitter.event().reconnectTime(RECONNECT_MILLIS).comment(CONNECTED));
        hub.subscribe(sink, expiresAt);
        return emitter;
    }
}
