package com.itsupport.commandcenter.importexport.domain;

import com.itsupport.commandcenter.shared.error.ConflictException;
import com.itsupport.commandcenter.shared.error.DomainRuleViolationException;
import com.itsupport.commandcenter.shared.persistence.AuditedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * An uploaded file (table {@code import_jobs}): previewed first, imported only once and only after
 * an explicit confirmation. The file itself is not kept, only its rows.
 */
@Entity
@Table(name = "import_jobs")
public class ImportJob extends AuditedEntity {

    public static final int FILE_NAME_MAX = 255;

    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "app_user_id", nullable = false, updatable = false)
    private UUID appUserId;

    @Column(name = "file_name", nullable = false, updatable = false, length = FILE_NAME_MAX)
    private String fileName;

    @Enumerated(EnumType.STRING)
    @Column(name = "file_type", nullable = false, updatable = false, length = 30)
    private ImportFileType fileType;

    @Column(name = "file_size_bytes", nullable = false, updatable = false)
    private long fileSizeBytes;

    @Column(name = "sha256_checksum", nullable = false, updatable = false, length = 64)
    private String sha256Checksum;

    @Enumerated(EnumType.STRING)
    @Column(name = "job_status", nullable = false, length = 30)
    private ImportJobStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "duplicate_strategy", length = 30)
    private DuplicateStrategy duplicateStrategy;

    @Column(name = "total_rows", nullable = false)
    private int totalRows;

    @Column(name = "valid_rows", nullable = false)
    private int validRows;

    @Column(name = "error_rows", nullable = false)
    private int errorRows;

    @Column(name = "imported_rows", nullable = false)
    private int importedRows;

    @Column(name = "skipped_rows", nullable = false)
    private int skippedRows;

    @Column(name = "confirmed_at")
    private Instant confirmedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    /** For JPA only. */
    protected ImportJob() {
    }

    public ImportJob(UUID id, UUID appUserId, String fileName, ImportFileType fileType, long fileSizeBytes,
            String sha256Checksum) {
        super(id);
        this.appUserId = Objects.requireNonNull(appUserId, "appUserId");
        this.fileName = Objects.requireNonNull(fileName, "fileName");
        this.fileType = Objects.requireNonNull(fileType, "fileType");
        this.fileSizeBytes = fileSizeBytes;
        this.sha256Checksum = Objects.requireNonNull(sha256Checksum, "sha256Checksum");
        this.status = ImportJobStatus.PREVIEWED;
    }

    /** Records the result of checking the rows; possible until the import is confirmed. */
    public void previewed(int validRows, int errorRows) {
        requirePreviewed();
        this.validRows = validRows;
        this.errorRows = errorRows;
        this.totalRows = validRows + errorRows;
    }

    /** @throws ConflictException (409) when the import was already confirmed */
    public void requirePreviewed() {
        if (status != ImportJobStatus.PREVIEWED) {
            throw new ConflictException("This import was already confirmed.");
        }
    }

    /**
     * Confirms the import. The version check keeps a second, simultaneous confirmation out.
     *
     * @throws ConflictException            (409) when it was already confirmed
     * @throws DomainRuleViolationException (422) when no row can be imported
     */
    public void start(DuplicateStrategy strategy, Instant at) {
        requirePreviewed();
        if (validRows == 0) {
            throw new DomainRuleViolationException("The file has no valid row to import.");
        }
        this.duplicateStrategy = Objects.requireNonNull(strategy, "strategy");
        this.confirmedAt = at;
        this.status = ImportJobStatus.IMPORTING;
    }

    public void progress(int imported, int skipped) {
        this.importedRows += imported;
        this.skippedRows += skipped;
    }

    public void finish(boolean completed, Instant at) {
        this.status = completed ? ImportJobStatus.COMPLETED : ImportJobStatus.FAILED;
        this.completedAt = at;
    }

    public UUID getAppUserId() {
        return appUserId;
    }

    public String getFileName() {
        return fileName;
    }

    public ImportFileType getFileType() {
        return fileType;
    }

    public long getFileSizeBytes() {
        return fileSizeBytes;
    }

    public ImportJobStatus getStatus() {
        return status;
    }

    public DuplicateStrategy getDuplicateStrategy() {
        return duplicateStrategy;
    }

    public int getTotalRows() {
        return totalRows;
    }

    public int getValidRows() {
        return validRows;
    }

    public int getErrorRows() {
        return errorRows;
    }

    public int getImportedRows() {
        return importedRows;
    }

    public int getSkippedRows() {
        return skippedRows;
    }

    public Instant getConfirmedAt() {
        return confirmedAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }
}
