package com.itsupport.commandcenter.realtime.api;

import com.itsupport.commandcenter.realtime.api.dto.ServerEventResponse;
import com.itsupport.commandcenter.realtime.application.ServerEvent;
import com.itsupport.commandcenter.realtime.application.ServerEventSink;
import java.io.IOException;
import org.springframework.http.MediaType;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * {@link ServerEventSink} on a Spring MVC {@link SseEmitter}. Wire format per message:
 * {@code id: <uuid>}, {@code event: <type>}, {@code data: <ServerEventResponse JSON>}; heartbeats
 * are SSE comment lines ({@code :heartbeat}), which clients ignore.
 */
final class SseEventSink implements ServerEventSink {

    static final String HEARTBEAT = "heartbeat";

    private final SseEmitter emitter;

    SseEventSink(SseEmitter emitter) {
        this.emitter = emitter;
    }

    @Override
    public void send(ServerEvent event) throws IOException {
        emitter.send(SseEmitter.event()
                .id(event.id().toString())
                .name(event.type())
                .data(ServerEventResponse.from(event), MediaType.APPLICATION_JSON));
    }

    @Override
    public void heartbeat() throws IOException {
        emitter.send(SseEmitter.event().comment(HEARTBEAT));
    }

    @Override
    public void complete() {
        emitter.complete();
    }
}
