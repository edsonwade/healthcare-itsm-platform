package com.itsupport.commandcenter.realtime.application;

import com.itsupport.commandcenter.realtime.domain.NotificationRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class NotificationQueryService {

    private final NotificationRepository notifications;

    public NotificationQueryService(NotificationRepository notifications) {
        this.notifications = notifications;
    }

    public Page<NotificationView> list(UUID userId, Pageable pageable) {
        return notifications.findByUserIdOrderByCreatedAtDesc(userId, pageable)
                .map(NotificationView::from);
    }

    public long unreadCount(UUID userId) {
        return notifications.countUnreadByUserId(userId);
    }
}
