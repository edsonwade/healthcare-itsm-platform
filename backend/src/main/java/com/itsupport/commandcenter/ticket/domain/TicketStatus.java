package com.itsupport.commandcenter.ticket.domain;

/**
 * Ticket lifecycle states (APPLICATION_ARCHITECTURE.md §3), owned by the application and
 * independent of EasyVista. Stored by name in {@code tickets.status} ({@code ck_tickets_status}).
 */
public enum TicketStatus {
    NEW,
    TO_DO,
    IN_PROGRESS,
    WAITING,
    RESOLVED,
    REOPENED,
    ARCHIVED
}
