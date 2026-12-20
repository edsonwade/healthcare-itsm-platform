package com.itsupport.commandcenter.realtime.application;

import java.io.IOException;

/**
 * Port: one open stream to one browser tab. Implemented in {@code realtime.api} on top of Spring
 * MVC's {@code SseEmitter}, so this layer never depends on the web framework.
 *
 * <p>{@link #send} and {@link #heartbeat} throw when the client is gone; the hub then drops the
 * connection.
 */
public interface ServerEventSink {

    void send(ServerEvent event) throws IOException;

    /** A comment line that keeps proxies from closing an idle stream. */
    void heartbeat() throws IOException;

    /** Ends the stream normally; the client reconnects with a fresh access token. */
    void complete();
}
