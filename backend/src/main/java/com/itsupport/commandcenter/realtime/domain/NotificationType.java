package com.itsupport.commandcenter.realtime.domain;

/**
 * Stored notification types (TASK-052). Stored by name in {@code notifications.type}
 * ({@code ck_notif_type}).
 */
public enum NotificationType {
    TICKET_CREATED,
    TICKET_REOPENED,
    SLA_AT_RISK,
    SLA_BREACHED,
    IMPORT_COMPLETED
}
