package com.itsupport.commandcenter.realtime.api.dto;

import com.itsupport.commandcenter.realtime.application.NotificationView;
import java.time.Instant;
import java.util.UUID;

public record NotificationResponse(UUID id, String type, UUID ticketId, String title, String body,
        String groupKey, boolean read, Instant createdAt) {

    public static NotificationResponse from(NotificationView view) {
        return new NotificationResponse(view.id(), view.typeName(), view.ticketId(), view.title(),
                view.body(), view.groupKey(), view.read(), view.createdAt());
    }
}
