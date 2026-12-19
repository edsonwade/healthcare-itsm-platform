package com.itsupport.commandcenter.ticket.application;

import com.itsupport.commandcenter.shared.error.NotFoundException;
import com.itsupport.commandcenter.ticket.application.port.AttachmentStoragePort;
import com.itsupport.commandcenter.ticket.domain.TicketAttachment;
import com.itsupport.commandcenter.ticket.domain.TicketAttachmentRepository;
import com.itsupport.commandcenter.ticket.domain.TicketRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Reads of ticket attachments; every signed-in role may list and download them. */
@Service
@Transactional(readOnly = true)
public class TicketAttachmentQueryService {

    private final TicketRepository tickets;
    private final TicketAttachmentRepository attachments;
    private final AttachmentStoragePort storage;

    public TicketAttachmentQueryService(TicketRepository tickets, TicketAttachmentRepository attachments,
            AttachmentStoragePort storage) {
        this.tickets = tickets;
        this.attachments = attachments;
        this.storage = storage;
    }

    /** The ticket's attachments, oldest first. */
    public List<TicketAttachmentView> attachments(UUID ticketId) {
        if (!tickets.existsById(ticketId)) {
            throw NotFoundException.of("Ticket", ticketId);
        }
        return attachments.findAllByTicketIdOrderByCreatedAtAscIdAsc(ticketId).stream()
                .map(TicketViews::attachment)
                .toList();
    }

    public TicketAttachmentView attachment(UUID ticketId, UUID attachmentId) {
        return TicketViews.attachment(find(ticketId, attachmentId));
    }

    /** The metadata and an open stream of the bytes; the caller closes the stream. */
    public AttachmentContent content(UUID ticketId, UUID attachmentId) {
        TicketAttachment attachment = find(ticketId, attachmentId);
        return new AttachmentContent(TicketViews.attachment(attachment), storage.open(attachment.getStorageKey()));
    }

    private TicketAttachment find(UUID ticketId, UUID attachmentId) {
        return attachments.findByIdAndTicketId(attachmentId, ticketId)
                .orElseThrow(() -> NotFoundException.of("Attachment", attachmentId));
    }
}
