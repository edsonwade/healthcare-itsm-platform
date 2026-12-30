package com.itsupport.commandcenter.realtime.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class NotificationTest {

    private static final UUID ID = UUID.randomUUID();
    private static final UUID USER_ID = UUID.randomUUID();
    private static final UUID TICKET_ID = UUID.randomUUID();
    private static final Instant NOW = Instant.parse("2026-12-30T10:00:00Z");

    @Test
    void constructsSetsAllFields() {
        Notification n = new Notification(ID, USER_ID, NotificationType.TICKET_CREATED, TICKET_ID,
                "Title", "Body", "group-1", NOW);

        assertThat(n.getId()).isEqualTo(ID);
        assertThat(n.getUserId()).isEqualTo(USER_ID);
        assertThat(n.getType()).isEqualTo(NotificationType.TICKET_CREATED);
        assertThat(n.getTicketId()).isEqualTo(TICKET_ID);
        assertThat(n.getTitle()).isEqualTo("Title");
        assertThat(n.getBody()).isEqualTo("Body");
        assertThat(n.getGroupKey()).isEqualTo("group-1");
        assertThat(n.isRead()).isFalse();
        assertThat(n.getCreatedAt()).isEqualTo(NOW);
    }

    @Test
    void constructsWithNullOptionalFields() {
        Notification n = new Notification(ID, USER_ID, NotificationType.SLA_BREACHED, null,
                "SLA breached", null, null, NOW);

        assertThat(n.getTicketId()).isNull();
        assertThat(n.getBody()).isNull();
        assertThat(n.getGroupKey()).isNull();
    }

    @Test
    void markReadSetsFlag() {
        Notification n = new Notification(ID, USER_ID, NotificationType.IMPORT_COMPLETED, null,
                "Done", "10 imported", "import:abc", NOW);
        assertThat(n.isRead()).isFalse();

        n.markRead();

        assertThat(n.isRead()).isTrue();
    }

    @Test
    void rejectsNullUserId() {
        assertThatThrownBy(() -> new Notification(ID, null, NotificationType.TICKET_CREATED, TICKET_ID,
                "Title", "Body", null, NOW))
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("userId");
    }

    @Test
    void rejectsNullType() {
        assertThatThrownBy(() -> new Notification(ID, USER_ID, null, TICKET_ID,
                "Title", "Body", null, NOW))
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("type");
    }

    @Test
    void rejectsNullTitle() {
        assertThatThrownBy(() -> new Notification(ID, USER_ID, NotificationType.TICKET_CREATED, TICKET_ID,
                null, "Body", null, NOW))
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("title");
    }

    @Test
    void rejectsNullCreatedAt() {
        assertThatThrownBy(() -> new Notification(ID, USER_ID, NotificationType.TICKET_CREATED, TICKET_ID,
                "Title", "Body", null, null))
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("createdAt");
    }

    @Test
    void allNotificationTypesExist() {
        assertThat(NotificationType.values()).containsExactly(
                NotificationType.TICKET_CREATED,
                NotificationType.TICKET_REOPENED,
                NotificationType.SLA_AT_RISK,
                NotificationType.SLA_BREACHED,
                NotificationType.IMPORT_COMPLETED);
    }
}
