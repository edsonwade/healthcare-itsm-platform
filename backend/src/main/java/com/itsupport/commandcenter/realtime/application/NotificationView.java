package com.itsupport.commandcenter.realtime.application;

import com.itsupport.commandcenter.realtime.domain.Notification;
import java.time.Instant;
import java.util.UUID;

public record NotificationView(UUID id, String typeName, UUID ticketId, String title,
        String body, String groupKey, boolean read, Instant createdAt) {

    public static NotificationView from(Notification entity) {
        return new NotificationView(entity.getId(), entity.getType().name(), entity.getTicketId(),
                entity.getTitle(), entity.getBody(), entity.getGroupKey(), entity.isRead(),
                entity.getCreatedAt());
    }
}
