package com.itsupport.commandcenter.ticket.application;

import com.itsupport.commandcenter.ticket.domain.Ticket;
import com.itsupport.commandcenter.ticket.domain.TicketAttachment;
import com.itsupport.commandcenter.ticket.domain.TicketComment;
import com.itsupport.commandcenter.ticket.domain.TicketLifecycle;
import com.itsupport.commandcenter.ticket.domain.TicketSourceDetails;
import com.itsupport.commandcenter.ticket.domain.TicketStatus;
import com.itsupport.commandcenter.ticket.domain.TicketStatusHistory;
import java.util.List;
import java.util.UUID;

/** Static mappers from ticket entities to views; entities never leave the application layer. */
final class TicketViews {

    private TicketViews() {
    }

    static TicketSummaryView summary(Ticket ticket, boolean favorite) {
        return new TicketSummaryView(ticket.getId(), ticket.getEasyVistaReference().value(), ticket.getSubject(),
                ticket.getPriorityCode(), name(ticket.getStatus()), ticket.getCategoryId(), ticket.getSubcategoryId(),
                ticket.getReceivedAt(), ticket.getUpdatedAt(), favorite, version(ticket.getVersion()),
                ticket.getRequesterName(), source(ticket.sourceDetails()));
    }

    static TicketCommentView comment(TicketComment comment) {
        return new TicketCommentView(comment.getId(), comment.getTicketId(), comment.getBody(),
                comment.getCreatedAt(), comment.getCreatedBy(), comment.getUpdatedAt(), comment.getUpdatedBy(),
                version(comment.getVersion()));
    }

    static TicketAttachmentView attachment(TicketAttachment attachment) {
        return new TicketAttachmentView(attachment.getId(), attachment.getTicketId(), attachment.getOriginalName(),
                attachment.getContentType(), attachment.getSizeBytes(), attachment.getSha256Checksum(),

                attachment.getCreatedAt(), attachment.getCreatedBy(), attachment.getAffectedApplication(),
                attachment.getScreenLabel(), attachment.getExtractedText());

                attachment.getCreatedAt(), attachment.getCreatedBy());

    }

    private static long version(Long version) {
        return version == null ? 0L : version;
    }

    private static String name(TicketStatus status) {
        return status == null ? null : status.name();
    }

    static TicketView ticket(Ticket ticket, List<UUID> tagIds, boolean favorite) {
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
                name(ticket.getStatus()),
                TicketLifecycle.allowedTargets(ticket.getStatus()).stream().sorted().map(TicketStatus::name).toList(),
                ticket.getAnalystId(),
                ticket.getReceivedAt(),
                ticket.getFirstResponseAt(),
                ticket.getInvestigationAt(),
                ticket.getResolvedAt(),
                ticket.getArchivedAt(),
                name(ticket.getStatusBeforeArchive()),
                List.copyOf(tagIds),
                favorite,
                ticket.getCreatedAt(),
                ticket.getCreatedBy(),
                ticket.getUpdatedAt(),
                ticket.getUpdatedBy(),
                version(ticket.getVersion()),
                source(ticket.sourceDetails()),
                ticket.getAffectedApplication(),
                ticket.getPastedText());
    }

    static TicketSourceView source(TicketSourceDetails details) {
        return new TicketSourceView(details.requesterEmail(), details.entityName(), details.supportTechnician(),
                details.delayState(), details.releaseNumber(), details.additionalInfo());
    }

    static TicketStatusHistoryView history(TicketStatusHistory row) {
        return new TicketStatusHistoryView(row.getId(), row.getTicketId(), name(row.getPreviousStatus()),
                name(row.getNewStatus()), row.getChangedAt(), row.getChangedBy(), row.getReason(), row.getChangeNote());
    }
}
