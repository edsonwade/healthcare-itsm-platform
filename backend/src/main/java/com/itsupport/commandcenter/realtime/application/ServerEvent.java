package com.itsupport.commandcenter.realtime.application;

import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * One message on {@code /api/v1/stream} (BACKEND_ARCHITECTURE.md §9): {@code {id, type, ticketId,
 * payload, occurredAt}}. The payload holds identifiers and codes only, never free text a user typed,
 * so a stream never carries more than the client may already read through the API.
 *
 * @param id         unique event id (UUIDv7), sent as the SSE {@code id:} line
 * @param type       event name, one of the {@code TYPE_*} constants, sent as the SSE {@code event:} line
 * @param ticketId   ticket the event is about
 * @param payload    small, type-specific details; never {@code null}
 * @param occurredAt when the change happened (the publishing transaction's clock time)
 */
public record ServerEvent(UUID id, String type, UUID ticketId, Map<String, Object> payload, Instant occurredAt) {

    public static final String TYPE_TICKET_CREATED = "ticket.created";
    public static final String TYPE_TICKET_UPDATED = "ticket.updated";
    public static final String TYPE_TICKET_STATUS_CHANGED = "ticket.status-changed";
    public static final String TYPE_NOTIFICATION = "notification";

    public ServerEvent {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(occurredAt, "occurredAt");
        // Values may be null (for example no previous status), so no Map.copyOf here.
        payload = payload == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(payload));
    }
}
