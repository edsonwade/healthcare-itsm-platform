package com.itsupport.commandcenter.ticket.api.dto;

import com.itsupport.commandcenter.ticket.application.TicketCommentView;
import com.itsupport.commandcenter.ticket.application.TicketSourceView;
import com.itsupport.commandcenter.ticket.application.TicketStatusHistoryView;
import com.itsupport.commandcenter.ticket.application.TicketSummaryView;
import com.itsupport.commandcenter.ticket.application.TicketView;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Response bodies of the ticket API, mapped from application views. */
public final class TicketResponses {

    private TicketResponses() {
    }

    /** A ticket; {@code allowedTargets} are the statuses it can move to now. */
    public record TicketResponse(UUID id, String easyVistaReference, String subject, String description,
            String errorMessage, String requesterName, UUID categoryId, UUID subcategoryId, String priorityCode,
            String status, List<String> allowedTargets, Instant receivedAt, Instant firstResponseAt,
            Instant investigationAt, Instant resolvedAt, Instant archivedAt, String statusBeforeArchive,
            List<UUID> tagIds, boolean favorite, Instant createdAt, String createdBy, Instant updatedAt,
            String updatedBy, long version, TicketSourceView source, String affectedApplication, String pastedText) {

        public static TicketResponse from(TicketView view) {
            return new TicketResponse(view.id(), view.easyVistaReference(), view.subject(), view.description(),
                    view.errorMessage(), view.requesterName(), view.categoryId(), view.subcategoryId(),
                    view.priorityCode(), view.status(), view.allowedTargets(), view.receivedAt(),
                    view.firstResponseAt(), view.investigationAt(), view.resolvedAt(), view.archivedAt(),
                    view.statusBeforeArchive(), view.tagIds(), view.favorite(), view.createdAt(), view.createdBy(),
                    view.updatedAt(), view.updatedBy(), view.version(), view.source(), view.affectedApplication(),
                    view.pastedText());
        }
    }

    /** One row of the ticket list. */
    public record TicketSummaryResponse(UUID id, String easyVistaReference, String subject, String priorityCode,
            String status, UUID categoryId, UUID subcategoryId, Instant receivedAt, Instant updatedAt,
            boolean favorite, long version, String requesterName, TicketSourceView source) {

        public static TicketSummaryResponse from(TicketSummaryView view) {
            return new TicketSummaryResponse(view.id(), view.easyVistaReference(), view.subject(),
                    view.priorityCode(), view.status(), view.categoryId(), view.subcategoryId(), view.receivedAt(),
                    view.updatedAt(), view.favorite(), view.version(), view.requesterName(), view.source());
        }
    }

    /** One status history row; {@code previousStatus} is null for the registration. */
    public record StatusHistoryResponse(UUID id, String previousStatus, String newStatus,
            Instant changedAt, String changedBy, String reason, String note) {

        public static StatusHistoryResponse from(TicketStatusHistoryView view) {
            return new StatusHistoryResponse(view.id(), view.previousStatus(), view.newStatus(), view.changedAt(),
                    view.changedBy(), view.reason(), view.note());
        }
    }

    /** A comment; {@code createdBy} is its author. */
    public record CommentResponse(UUID id, String body, Instant createdAt, String createdBy, Instant updatedAt,
            String updatedBy, long version) {

        public static CommentResponse from(TicketCommentView view) {
            return new CommentResponse(view.id(), view.body(), view.createdAt(), view.createdBy(),
                    view.updatedAt(), view.updatedBy(), view.version());
        }
    }
}
