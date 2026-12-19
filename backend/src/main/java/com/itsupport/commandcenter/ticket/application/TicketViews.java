package com.itsupport.commandcenter.ticket.application;

import com.itsupport.commandcenter.ticket.domain.Ticket;
import com.itsupport.commandcenter.ticket.domain.TicketLifecycle;
import com.itsupport.commandcenter.ticket.domain.TicketStatusHistory;

/** Static mappers from ticket entities to views; entities never leave the application layer. */
final class TicketViews {

    private TicketViews() {
    }

    static TicketView ticket(Ticket ticket) {
        return new TicketView(
                ticket.getId(),
                ticket.getEasyVistaReference().value(),
                ticket.getSubject(),
                ticket.getDescription(),
                ticket.getErrorMessage(),
                ticket.getRequesterName(),
                ticket.getCategoryId(),
                ticket.getSubcategoryId(),
                ticket.getPriorityCode(),
                ticket.getStatus(),
                TicketLifecycle.allowedTargets(ticket.getStatus()),
                ticket.getAnalystId(),
                ticket.getReceivedAt(),
                ticket.getFirstResponseAt(),
                ticket.getInvestigationAt(),
                ticket.getResolvedAt(),
                ticket.getArchivedAt(),
                ticket.getStatusBeforeArchive(),
                ticket.getCreatedAt(),
                ticket.getCreatedBy(),
                ticket.getUpdatedAt(),
                ticket.getUpdatedBy(),
                ticket.getVersion() == null ? 0L : ticket.getVersion());
    }

    static TicketStatusHistoryView history(TicketStatusHistory row) {
        return new TicketStatusHistoryView(row.getId(), row.getTicketId(), row.getPreviousStatus(),
                row.getNewStatus(), row.getChangedAt(), row.getChangedBy(), row.getReason(), row.getChangeNote());
    }
}
