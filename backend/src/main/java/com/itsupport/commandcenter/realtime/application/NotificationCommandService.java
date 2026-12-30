package com.itsupport.commandcenter.realtime.application;

import com.itsupport.commandcenter.realtime.domain.Notification;
import com.itsupport.commandcenter.realtime.domain.NotificationRepository;
import com.itsupport.commandcenter.realtime.domain.NotificationType;
import com.itsupport.commandcenter.shared.error.ForbiddenOperationException;
import com.itsupport.commandcenter.shared.error.NotFoundException;
import com.itsupport.commandcenter.shared.id.UuidGenerator;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class NotificationCommandService {

    private final NotificationRepository notifications;
    private final NotificationUserPort users;
    private final UuidGenerator ids;

    public NotificationCommandService(NotificationRepository notifications, NotificationUserPort users,
            UuidGenerator ids) {
        this.notifications = notifications;
        this.users = users;
        this.ids = ids;
    }

    public void notifyAllUsers(NotificationType type, UUID ticketId, String title, String body, Instant at) {
        List<UUID> userIds = users.allEnabledUserIds();
        for (UUID userId : userIds) {
            notifications.save(new Notification(ids.next(), userId, type, ticketId, title, body, null, at));
        }
    }

    public void notifyUser(UUID userId, NotificationType type, UUID ticketId, String title, String body,
            String groupKey, Instant at) {
        notifications.save(new Notification(ids.next(), userId, type, ticketId, title, body, groupKey, at));
    }

    public void markRead(UUID notificationId, UUID userId) {
        Notification notification = notifications.findById(notificationId)
                .orElseThrow(() -> NotFoundException.of("Notification", notificationId));
        if (!notification.getUserId().equals(userId)) {
            throw new ForbiddenOperationException("notification.not-yours");
        }
        notification.markRead();
    }

    public int markAllRead(UUID userId) {
        return notifications.markAllReadByUserId(userId);
    }
}
