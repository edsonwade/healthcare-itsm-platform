package com.itsupport.commandcenter.realtime.api.dto;

import com.itsupport.commandcenter.realtime.application.ServerEvent;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/** JSON {@code data:} of one stream message (BACKEND_ARCHITECTURE.md §9). */
public record ServerEventResponse(UUID id, String type, UUID ticketId, Map<String, Object> payload,
        Instant occurredAt) {

    public static ServerEventResponse from(ServerEvent event) {
        return new ServerEventResponse(event.id(), event.type(), event.ticketId(), event.payload(),
                event.occurredAt());
    }
}
