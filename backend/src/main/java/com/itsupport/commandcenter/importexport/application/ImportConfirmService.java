package com.itsupport.commandcenter.importexport.application;

import com.itsupport.commandcenter.importexport.domain.DuplicateStrategy;
import com.itsupport.commandcenter.shared.error.ApplicationException;
import com.itsupport.commandcenter.shared.error.ConflictException;
import com.itsupport.commandcenter.shared.error.DomainRuleViolationException;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;

/**
 * {@code ConfirmImport}. Deliberately not transactional: each chunk of rows commits on its own. When a
 * chunk fails, its rows are imported one by one, so one bad row costs only itself and is recorded
 * with the reason. Owner only.
 */
@Service
@PreAuthorize("hasRole('OWNER')")
public class ImportConfirmService {

    private static final Logger LOG = LoggerFactory.getLogger(ImportConfirmService.class);

    private final ImportJobWriter writer;
    private final ImportProperties properties;

    ImportConfirmService(ImportJobWriter writer, ImportProperties properties) {
        this.writer = writer;
        this.properties = properties;
    }

    /**
     * Imports the valid rows of a previewed file.
     *
     * @param duplicateStrategy {@code SKIP} or {@code UPDATE}: what to do with tickets that exist
     * @throws ConflictException            (409) when the import was already confirmed
     * @throws DomainRuleViolationException (422) when no row is valid
     */
    public void confirm(UUID jobId, String duplicateStrategy) {
        List<UUID> rows = writer.start(jobId, DuplicateStrategy.valueOf(duplicateStrategy));
        try {
            for (int from = 0; from < rows.size(); from += properties.chunkSize()) {
                importChunk(jobId, rows.subList(from, Math.min(from + properties.chunkSize(), rows.size())));
            }
        } catch (RuntimeException stopped) {
            writer.finish(jobId, false);
            throw stopped;
        }
        writer.finish(jobId, true);
    }

    private void importChunk(UUID jobId, List<UUID> chunk) {
        try {
            writer.importRows(jobId, chunk);
        } catch (RuntimeException failed) {
            LOG.warn("Import {}: a chunk of {} rows failed ({}); importing its rows one by one", jobId, chunk.size(),
                    failed.getClass().getSimpleName());
            chunk.forEach(row -> importOne(jobId, row));
        }
    }

    private void importOne(UUID jobId, UUID row) {
        try {
            writer.importRows(jobId, List.of(row));
        } catch (RuntimeException failed) {
            LOG.warn("Import {}: row {} failed ({})", jobId, row, failed.getClass().getSimpleName());
            writer.fail(row, failed instanceof ApplicationException
                    ? failed.getMessage() : "The row could not be stored.");
        }
    }
}
