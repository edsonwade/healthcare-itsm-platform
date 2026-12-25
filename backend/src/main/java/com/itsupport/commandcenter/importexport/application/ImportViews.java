package com.itsupport.commandcenter.importexport.application;

import com.itsupport.commandcenter.importexport.domain.ImportChangeKind;
import com.itsupport.commandcenter.importexport.domain.ImportColumn;
import com.itsupport.commandcenter.importexport.domain.ImportJob;
import com.itsupport.commandcenter.importexport.domain.ImportJobRow;
import com.itsupport.commandcenter.importexport.domain.ImportJobRowRepository.Count;
import com.itsupport.commandcenter.importexport.domain.ImportRowStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Read models of an import. */
public final class ImportViews {

    private ImportViews() {
    }

    /**
     * An import and its counts. {@code newTickets} to {@code unchangedTickets} say what the valid rows
     * mean for the stored tickets; {@code importedRows} to {@code failedRows} what became of them.
     *
     * @param unknownStatuses statuses of the file nobody said the meaning of yet; their rows are errors
     *                        until then
     */
    public record ImportJobView(UUID id, String fileName, String fileType, long fileSizeBytes, String status,
            String duplicateStrategy, int totalRows, int validRows, int errorRows, long newTickets,
            long reopenedTickets, long changedTickets, long unchangedTickets, int importedRows, int skippedRows,
            long failedRows, List<String> unknownStatuses, Instant createdAt, Instant confirmedAt,
            Instant completedAt) {
    }

    /** A row; {@code messages} are its errors when it is INVALID or FAILED, notices otherwise. */
    public record ImportRowView(int line, String easyVistaReference, String subject, String status, String kind,
            List<String> changedFields, List<String> messages, UUID ticketId) {
    }

    static ImportJobView job(ImportJob job, List<Count> counts, List<String> unknownStatuses) {
        return new ImportJobView(job.getId(), job.getFileName(), job.getFileType().name(), job.getFileSizeBytes(),
                job.getStatus().name(), name(job.getDuplicateStrategy()), job.getTotalRows(), job.getValidRows(),
                job.getErrorRows(), total(counts, ImportChangeKind.NEW), total(counts, ImportChangeKind.REOPENED),
                total(counts, ImportChangeKind.CHANGED), total(counts, ImportChangeKind.UNCHANGED),
                job.getImportedRows(), job.getSkippedRows(),
                counts.stream().filter(count -> count.status() == ImportRowStatus.FAILED).mapToLong(Count::total).sum(),
                unknownStatuses, job.getCreatedAt(), job.getConfirmedAt(), job.getCompletedAt());
    }

    static ImportRowView row(ImportJobRow row, ImportRowValues values) {
        return new ImportRowView(row.getLineNumber(), values.cell(ImportColumn.REFERENCE),
                values.cell(ImportColumn.SUBJECT), row.getRowStatus().name(), name(row.getChangeKind()),
                values.changedFields(), row.messages(), row.getTicketId());
    }

    private static long total(List<Count> counts, ImportChangeKind kind) {
        return counts.stream().filter(count -> count.kind() == kind).mapToLong(Count::total).sum();
    }

    private static String name(Enum<?> value) {
        return value == null ? null : value.name();
    }
}
