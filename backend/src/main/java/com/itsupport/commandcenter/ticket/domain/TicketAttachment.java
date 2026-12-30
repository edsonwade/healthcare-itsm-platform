package com.itsupport.commandcenter.ticket.domain;

import com.itsupport.commandcenter.shared.error.InvalidArgumentException;
import com.itsupport.commandcenter.shared.persistence.CreationAuditedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Metadata of a file attached to a ticket ({@code ticket_attachments}); the bytes live under
 * {@code app.attachments.root} at {@link #getStorageKey()} (SECURITY_ARCHITECTURE.md §6).
 * Attachments are never changed once stored; {@code created_by} is the uploader.
 */
@Entity
@Table(name = "ticket_attachments")
public class TicketAttachment extends CreationAuditedEntity {

    private static final Pattern SHA256_HEX = Pattern.compile("[0-9a-f]{64}");

    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "ticket_id", nullable = false, updatable = false)
    private UUID ticketId;

    @Column(name = "original_name", nullable = false, updatable = false, length = AttachmentFileName.MAX)
    private String originalName;

    @Column(name = "storage_key", nullable = false, updatable = false, length = 200)
    private String storageKey;

    @Column(name = "content_type", nullable = false, updatable = false, length = 100)
    private String contentType;

    @Column(name = "size_bytes", nullable = false, updatable = false)
    private long sizeBytes;

    @Column(name = "sha256_checksum", nullable = false, updatable = false, length = 64)
    private String sha256Checksum;


    @Column(name = "affected_application", length = 255)
    private String affectedApplication;

    @Column(name = "screen_label", length = 255)
    private String screenLabel;

    @Column(name = "extracted_text")
    private String extractedText;

    /** For JPA only. */
    protected TicketAttachment() {
    }

    public TicketAttachment(UUID id, UUID ticketId, AttachmentFileName name, AttachmentType type, String storageKey,
            long sizeBytes, String sha256Checksum) {
        super(id);
        this.ticketId = Objects.requireNonNull(ticketId, "ticketId");
        this.originalName = Objects.requireNonNull(name, "name").value();
        this.contentType = Objects.requireNonNull(type, "type").contentType();
        this.storageKey = Objects.requireNonNull(storageKey, "storageKey");
        if (sizeBytes <= 0) {
            throw new InvalidArgumentException("attachment.size.invalid");
        }
        this.sizeBytes = sizeBytes;
        if (sha256Checksum == null || !SHA256_HEX.matcher(sha256Checksum).matches()) {
            throw new InvalidArgumentException("attachment.checksum.invalid");
        }
        this.sha256Checksum = sha256Checksum;
    }

    public UUID getTicketId() {
        return ticketId;
    }

    public String getOriginalName() {
        return originalName;
    }

    public String getStorageKey() {
        return storageKey;
    }

    public String getContentType() {
        return contentType;
    }

    public long getSizeBytes() {
        return sizeBytes;
    }

    public String getSha256Checksum() {
        return sha256Checksum;
    }


    public String getAffectedApplication() {
        return affectedApplication;
    }

    public String getScreenLabel() {
        return screenLabel;
    }

    public String getExtractedText() {
        return extractedText;
    }

    /** Records the application, screen and confirmed extracted text for a photo attachment. */
    public void recordPhotoMetadata(String affectedApplication, String screenLabel, String extractedText) {
        this.affectedApplication = affectedApplication;
        this.screenLabel = screenLabel;
        this.extractedText = extractedText;
    }

}
