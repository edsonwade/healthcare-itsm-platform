package com.itsupport.commandcenter.realtime.application;

import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Registry of open streams and their fan-out (BACKEND_ARCHITECTURE.md §9, ADR-006, ADR-019).
 *
 * <p>Each connection remembers when the access token that opened it expires. A stream never
 * outlives its token: the web layer sets the emitter timeout to that instant, and every broadcast
 * and heartbeat also completes connections whose token has expired by the application clock, so a
 * revoked or expired session stops receiving events even if the timeout fires late.
 *
 * <p>Thread-safe: broadcasts (after-commit listeners on request threads), heartbeats (scheduler
 * thread) and emitter callbacks (container threads) may run at the same time.
 */
@Component
public class ServerEventHub {

    private static final Logger LOG = LoggerFactory.getLogger(ServerEventHub.class);

    private final Clock clock;
    private final Map<ServerEventSink, Instant> connections = new ConcurrentHashMap<>();

    public ServerEventHub(Clock clock) {
        this.clock = clock;
    }

    /**
     * Adds an open stream until {@code expiresAt}. A token that has already expired gets no
     * connection: the sink is completed at once and {@code false} is returned.
     */
    public boolean subscribe(ServerEventSink sink, Instant expiresAt) {
        Objects.requireNonNull(sink, "sink");
        Objects.requireNonNull(expiresAt, "expiresAt");
        if (!expiresAt.isAfter(clock.instant())) {
            sink.complete();
            return false;
        }
        connections.put(sink, expiresAt);
        LOG.debug("Stream opened ({} open)", connections.size());
        return true;
    }

    /** Forgets a stream that completed, timed out or failed (called by the emitter callbacks). */
    public void unsubscribe(ServerEventSink sink) {
        if (sink != null && connections.remove(sink) != null) {
            LOG.debug("Stream closed ({} open)", connections.size());
        }
    }

    /** Sends the event to every open stream whose token is still valid. */
    public void broadcast(ServerEvent event) {
        Objects.requireNonNull(event, "event");
        Instant now = clock.instant();
        connections.forEach((sink, expiresAt) -> {
            if (!expiresAt.isAfter(now)) {
                close(sink);
                return;
            }
            try {
                sink.send(event);
            } catch (IOException | RuntimeException gone) {
                drop(sink);
            }
        });
    }

    /** Keeps idle streams open and closes those whose token expired (default every 25 s). */
    @Scheduled(fixedDelayString = "${app.realtime.heartbeat:PT25S}",
            initialDelayString = "${app.realtime.heartbeat:PT25S}")
    public void heartbeat() {
        Instant now = clock.instant();
        connections.forEach((sink, expiresAt) -> {
            if (!expiresAt.isAfter(now)) {
                close(sink);
                return;
            }
            try {
                sink.heartbeat();
            } catch (IOException | RuntimeException gone) {
                drop(sink);
            }
        });
    }

    /** Number of open streams (monitoring and tests). */
    public int openStreams() {
        return connections.size();
    }

    private void close(ServerEventSink sink) {
        connections.remove(sink);
        try {
            sink.complete();
        } catch (RuntimeException alreadyClosed) {
            LOG.debug("Stream was already closed");
        }
    }

    private void drop(ServerEventSink sink) {
        LOG.debug("Stream dropped: the client is gone");
        close(sink);
    }
}
