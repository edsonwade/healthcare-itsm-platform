package com.itsupport.commandcenter.ticket.application;

import com.itsupport.commandcenter.shared.error.DomainRuleViolationException;
import com.itsupport.commandcenter.shared.error.NotFoundException;
import com.itsupport.commandcenter.shared.error.StorageException;


import com.itsupport.commandcenter.shared.id.UuidGenerator;
import com.itsupport.commandcenter.ticket.application.command.UploadAttachmentCommand;
import com.itsupport.commandcenter.ticket.application.port.AttachmentStoragePort;
import com.itsupport.commandcenter.ticket.application.port.AttachmentStoragePort.StoredFile;

import com.itsupport.commandcenter.ticket.application.port.ImageTextExtractionPort;

import com.itsupport.commandcenter.ticket.domain.AttachmentFileName;
import com.itsupport.commandcenter.ticket.domain.AttachmentType;
import com.itsupport.commandcenter.ticket.domain.Ticket;
import com.itsupport.commandcenter.ticket.domain.TicketAttachment;
import com.itsupport.commandcenter.ticket.domain.TicketAttachmentRepository;
import com.itsupport.commandcenter.ticket.domain.TicketRepository;
import java.io.IOException;
import java.io.InputStream;

import java.time.Clock;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Attaches files to tickets (SECURITY_ARCHITECTURE.md §6): OWNER and ANALYST only, never to an
 * archived ticket. A file is accepted only when its extension is on the allow-list, its first
 * bytes match that type, and it fits {@code app.attachments.max-size}. The bytes go to a
 * generated storage key; if the upload fails afterwards, the stored file is removed when the
 * transaction rolls back.
 */
@Service
@Transactional
@PreAuthorize("hasAnyRole('OWNER', 'ANALYST')")
public class TicketAttachmentCommandService {

    /** Entries read from an Office file's ZIP directory; a genuine document has far fewer. */
    static final int ZIP_ENTRY_LIMIT = 10_000;

    private static final Set<String> IMAGE_CONTENT_TYPES = Set.of("image/png", "image/jpeg");


    private final TicketRepository tickets;
    private final TicketAttachmentRepository attachments;
    private final AttachmentStoragePort storage;
    private final AttachmentProperties properties;

    private final ImageTextExtractionPort ocr;

    private final UuidGenerator ids;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    public TicketAttachmentCommandService(TicketRepository tickets, TicketAttachmentRepository attachments,

            AttachmentStoragePort storage, AttachmentProperties properties, ImageTextExtractionPort ocr,
            UuidGenerator ids, Clock clock, ApplicationEventPublisher events) {
    AttachmentStoragePort storage, AttachmentProperties properties, UuidGenerator ids, Clock clock,
            ApplicationEventPublisher events) {

        this.tickets = tickets;
        this.attachments = attachments;
        this.storage = storage;
        this.properties = properties;

        this.ocr = ocr;
        this.ids = ids;
        this.clock = clock;
        this.events = events;
    }

    /**
     * @throws NotFoundException (404) when the ticket does not exist
     * @throws com.itsupport.commandcenter.shared.error.ConflictException (409) when it is archived
     * @throws DomainRuleViolationException (422) for a refused name, type or content, or an empty file
     * @throws AttachmentTooLargeException (413) above {@code app.attachments.max-size}
     */
    public TicketAttachmentView upload(UploadAttachmentCommand command) {
        Ticket ticket = tickets.findById(command.ticketId())
                .orElseThrow(() -> NotFoundException.of("Ticket", command.ticketId()));
        ticket.requireEditable();
        AttachmentFileName name = new AttachmentFileName(command.fileName());
        AttachmentType type = allowedType(name);
        long maxBytes = properties.maxBytes();
        if (command.declaredSize() > maxBytes) {
            throw new AttachmentTooLargeException(maxBytes);
        }

        UUID id = ids.next();
        Instant now = clock.instant();
        StoredFile stored = storage.store(id, YearMonth.from(now.atOffset(ZoneOffset.UTC)), command.content(),
                maxBytes);
        removeOnRollback(stored.storageKey());
        if (stored.sizeBytes() == 0) {
            throw new DomainRuleViolationException("attachment.empty");
        }
        requireContentMatches(type, name, stored);

        TicketAttachment attachment = attachments.saveAndFlush(new TicketAttachment(id, ticket.getId(), name, type,
                stored.storageKey(), stored.sizeBytes(), stored.sha256Checksum()));
        events.publishEvent(new TicketAttachmentAdded(ticket.getId(), id, now));
        return TicketViews.attachment(attachment);
    }


    /** Extracts text from an image attachment using local OCR (AC-4: nothing leaves the machine). */
    public String extractText(UUID ticketId, UUID attachmentId) {
        TicketAttachment attachment = findAttachment(ticketId, attachmentId);
        if (!IMAGE_CONTENT_TYPES.contains(attachment.getContentType())) {
            throw new DomainRuleViolationException("attachment.ocr.not-image");
        }
        if (!ocr.isAvailable()) {
            throw new DomainRuleViolationException("attachment.ocr.unavailable");
        }
        try (InputStream stream = storage.open(attachment.getStorageKey())) {
            return ocr.extractText(stream);
        } catch (IOException e) {
            throw new StorageException(e, "attachment.read.failed");
        }
    }

    /** Saves the confirmed application, screen and extracted text on a photo attachment (AC-2, AC-3). */
    public TicketAttachmentView updateMetadata(UUID ticketId, UUID attachmentId, String affectedApplication,
            String screenLabel, String extractedText) {
        Ticket ticket = tickets.findById(ticketId)
                .orElseThrow(() -> NotFoundException.of("Ticket", ticketId));
        ticket.requireEditable();
        TicketAttachment attachment = findAttachment(ticketId, attachmentId);
        attachment.recordPhotoMetadata(affectedApplication, screenLabel, extractedText);
        return TicketViews.attachment(attachments.saveAndFlush(attachment));
    }

    private TicketAttachment findAttachment(UUID ticketId, UUID attachmentId) {
        return attachments.findByIdAndTicketId(attachmentId, ticketId)
                .orElseThrow(() -> NotFoundException.of("Attachment", attachmentId));
    }
    private AttachmentType allowedType(AttachmentFileName name) {
        Set<AttachmentType> allowed = properties.types();
        return AttachmentType.byExtension(name.extension()).filter(allowed::contains)
                .orElseThrow(() -> new DomainRuleViolationException("attachment.type.rejected",
                        name.extension(), accepted(allowed)));
    }

    private void requireContentMatches(AttachmentType type, AttachmentFileName name, StoredFile stored) {
        String extension = name.extension().toLowerCase(Locale.ROOT);
        if (!type.matches(stored.head())) {
            throw new DomainRuleViolationException("attachment.content.mismatch", extension);
        }
        if (type.requiredZipFolder().isPresent()) {
            List<String> entries = storage.zipEntryNames(stored.storageKey(), ZIP_ENTRY_LIMIT);
            String folder = type.requiredZipFolder().get();
            boolean genuine = entries.contains("[Content_Types].xml")
                    && entries.stream().anyMatch(entry -> entry.startsWith(folder));
            if (!genuine) {
                throw new DomainRuleViolationException("attachment.content.mismatch", extension);
            }
            if (entries.stream().anyMatch(entry -> entry.toLowerCase(Locale.ROOT).endsWith("vbaproject.bin"))) {
                throw new DomainRuleViolationException("attachment.macros");
            }
        }
    }

    private void removeOnRollback(String storageKey) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED) {
                    storage.remove(storageKey);
                }
            }
        });
    }

    private static String accepted(Set<AttachmentType> allowed) {
        return allowed.stream().flatMap(type -> type.extensions().stream()).sorted()
                .map(extension -> "." + extension).collect(Collectors.joining(", "));
    }
}
