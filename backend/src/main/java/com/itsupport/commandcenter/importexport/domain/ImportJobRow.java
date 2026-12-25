package com.itsupport.commandcenter.importexport.domain;

import com.itsupport.commandcenter.shared.persistence.CreationAuditedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.LastModifiedDate;

/** One row of an uploaded file (table {@code import_job_rows}), with its values and its outcome. */
@Entity
@Table(name = "import_job_rows")
public class ImportJobRow extends CreationAuditedEntity {

    public static final int REFERENCE_MAX = 50;
    public static final int MESSAGES_MAX = 2000;

    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "import_job_id", nullable = false, updatable = false)
    private UUID importJobId;

    @Column(name = "line_number", nullable = false, updatable = false)
    private int lineNumber;

    @Column(name = "easyvista_reference", length = REFERENCE_MAX)
    private String easyvistaReference;

    @Enumerated(EnumType.STRING)
    @Column(name = "row_status", nullable = false, length = 30)
    private ImportRowStatus rowStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "change_kind", length = 30)
    private ImportChangeKind changeKind;

    /** Errors of an INVALID or FAILED row, notices of any other; one per line. */
    @Column(name = "error_messages", length = MESSAGES_MAX)
    private String messages;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "raw_values")
    private String rawValues;

    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "ticket_id")
    private UUID ticketId;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @LastModifiedBy
    @Column(name = "updated_by", nullable = false, length = 100)
    private String updatedBy;

    /** For JPA only. */
    protected ImportJobRow() {
    }

    public ImportJobRow(UUID id, UUID importJobId, int lineNumber, String rawValues) {
        super(id);
        this.importJobId = importJobId;
        this.lineNumber = lineNumber;
        this.rawValues = rawValues;
    }

    public void replaceValues(String rawValues) {
        this.rawValues = rawValues;
    }

    public void valid(String reference, ImportChangeKind kind, UUID ticketId, List<String> notices) {
        this.easyvistaReference = reference;
        this.rowStatus = ImportRowStatus.VALID;
        this.changeKind = kind;
        this.ticketId = ticketId;
        this.messages = join(notices);
    }

    /** @param reference may be null or too long for the column, which is then left empty */
    public void invalid(String reference, List<String> problems) {
        this.easyvistaReference = reference == null || reference.length() > REFERENCE_MAX ? null : reference;
        this.rowStatus = ImportRowStatus.INVALID;
        this.changeKind = null;
        this.ticketId = null;
        this.messages = join(problems);
    }

    public void imported(UUID ticketId) {
        this.rowStatus = ImportRowStatus.IMPORTED;
        this.ticketId = ticketId;
    }

    public void skipped(String why) {
        this.rowStatus = ImportRowStatus.SKIPPED;
        this.messages = messages == null ? why : join(List.of(why, messages));
    }

    public void failed(String why) {
        this.rowStatus = ImportRowStatus.FAILED;
        this.messages = join(List.of(why));
    }

    private static String join(List<String> lines) {
        if (lines.isEmpty()) {
            return null;
        }
        String text = String.join("\n", lines);
        return text.length() <= MESSAGES_MAX ? text : text.substring(0, MESSAGES_MAX - 1) + "…";
    }

    public UUID getImportJobId() {
        return importJobId;
    }

    public int getLineNumber() {
        return lineNumber;
    }

    public String getEasyvistaReference() {
        return easyvistaReference;
    }

    public ImportRowStatus getRowStatus() {
        return rowStatus;
    }

    public ImportChangeKind getChangeKind() {
        return changeKind;
    }

    public List<String> messages() {
        return messages == null ? List.of() : messages.lines().toList();
    }

    public String getRawValues() {
        return rawValues;
    }

    public UUID getTicketId() {
        return ticketId;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public String getUpdatedBy() {
        return updatedBy;
    }
}
