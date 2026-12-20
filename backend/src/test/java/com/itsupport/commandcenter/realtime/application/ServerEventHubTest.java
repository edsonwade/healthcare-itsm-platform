package com.itsupport.commandcenter.realtime.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.itsupport.commandcenter.support.MutableClock;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** TASK-024: fan-out, heartbeat and token-expiry closing, on a fixed clock. */
class ServerEventHubTest {

    private static final Instant NOW = Instant.parse("2026-12-20T10:00:00Z");

    private final MutableClock clock = new MutableClock(NOW);
    private final ServerEventHub hub = new ServerEventHub(clock);

    @Test
    void shouldSendEveryEventToEveryOpenStream() {
        RecordingSink first = new RecordingSink();
        RecordingSink second = new RecordingSink();
        hub.subscribe(first, NOW.plusSeconds(600));
        hub.subscribe(second, NOW.plusSeconds(600));

        ServerEvent event = event();
        hub.broadcast(event);

        assertThat(first.events).containsExactly(event);
        assertThat(second.events).containsExactly(event);
        assertThat(hub.openStreams()).isEqualTo(2);
    }

    @Test
    void shouldRefuseAStreamWhoseTokenHasAlreadyExpired() {
        RecordingSink sink = new RecordingSink();

        boolean opened = hub.subscribe(sink, NOW);

        assertThat(opened).isFalse();
        assertThat(sink.completed).isTrue();
        assertThat(hub.openStreams()).isZero();
    }

    @Test
    void shouldCloseAStreamOnTheFirstBroadcastAfterItsTokenExpired() {
        RecordingSink expiring = new RecordingSink();
        RecordingSink valid = new RecordingSink();
        hub.subscribe(expiring, NOW.plusSeconds(60));
        hub.subscribe(valid, NOW.plusSeconds(600));

        clock.advance(Duration.ofSeconds(60));
        hub.broadcast(event());

        assertThat(expiring.events).isEmpty();
        assertThat(expiring.completed).isTrue();
        assertThat(valid.events).hasSize(1);
        assertThat(hub.openStreams()).isEqualTo(1);
    }

    @Test
    void shouldSendHeartbeatsAndCloseExpiredStreamsOnHeartbeat() {
        RecordingSink expiring = new RecordingSink();
        RecordingSink valid = new RecordingSink();
        hub.subscribe(expiring, NOW.plusSeconds(30));
        hub.subscribe(valid, NOW.plusSeconds(600));

        hub.heartbeat();
        clock.advance(Duration.ofSeconds(30));
        hub.heartbeat();

        assertThat(expiring.heartbeats).isEqualTo(1);
        assertThat(expiring.completed).isTrue();
        assertThat(valid.heartbeats).isEqualTo(2);
        assertThat(valid.completed).isFalse();
        assertThat(hub.openStreams()).isEqualTo(1);
    }

    @Test
    void shouldDropAStreamWhoseClientIsGoneAndKeepServingTheOthers() {
        RecordingSink gone = new RecordingSink();
        gone.failing = true;
        RecordingSink valid = new RecordingSink();
        hub.subscribe(gone, NOW.plusSeconds(600));
        hub.subscribe(valid, NOW.plusSeconds(600));

        hub.broadcast(event());
        hub.heartbeat();

        assertThat(gone.completed).isTrue();
        assertThat(valid.events).hasSize(1);
        assertThat(valid.heartbeats).isEqualTo(1);
        assertThat(hub.openStreams()).isEqualTo(1);
    }

    @Test
    void shouldForgetAStreamThatWasClosedByTheContainer() {
        RecordingSink sink = new RecordingSink();
        hub.subscribe(sink, NOW.plusSeconds(600));

        hub.unsubscribe(sink);
        hub.broadcast(event());

        assertThat(sink.events).isEmpty();
        assertThat(hub.openStreams()).isZero();
    }

    private static ServerEvent event() {
        return new ServerEvent(UUID.randomUUID(), ServerEvent.TYPE_TICKET_UPDATED, UUID.randomUUID(),
                Map.of("change", "fields"), NOW);
    }

    /** Fake port: records what the hub did with it. */
    private static final class RecordingSink implements ServerEventSink {

        private final List<ServerEvent> events = new ArrayList<>();
        private int heartbeats;
        private boolean completed;
        private boolean failing;

        @Override
        public void send(ServerEvent event) throws IOException {
            if (failing) {
                throw new IOException("client gone");
            }
            events.add(event);
        }

        @Override
        public void heartbeat() throws IOException {
            if (failing) {
                throw new IOException("client gone");
            }
            heartbeats++;
        }

        @Override
        public void complete() {
            completed = true;
        }
    }
}
