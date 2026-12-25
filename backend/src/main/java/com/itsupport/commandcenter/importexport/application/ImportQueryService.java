package com.itsupport.commandcenter.importexport.application;

import com.itsupport.commandcenter.importexport.application.ImportViews.ImportJobView;
import com.itsupport.commandcenter.importexport.application.ImportViews.ImportRowView;
import com.itsupport.commandcenter.importexport.domain.ImportChangeKind;
import com.itsupport.commandcenter.importexport.domain.ImportJob;
import com.itsupport.commandcenter.importexport.domain.ImportJobRepository;
import com.itsupport.commandcenter.importexport.domain.ImportJobRow;
import com.itsupport.commandcenter.importexport.domain.ImportJobRowRepository;
import com.itsupport.commandcenter.importexport.domain.ImportRowStatus;
import com.itsupport.commandcenter.shared.error.NotFoundException;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Reads imports and their rows. Owner only: the rows hold personal data. */
@Service
@Transactional(readOnly = true)
@PreAuthorize("hasRole('OWNER')")
public class ImportQueryService {

    private final ImportJobRepository jobs;
    private final ImportJobRowRepository rows;
    private final ImportRowCodec codec;

    ImportQueryService(ImportJobRepository jobs, ImportJobRowRepository rows, ImportRowCodec codec) {
        this.jobs = jobs;
        this.rows = rows;
        this.codec = codec;
    }

    /** @throws NotFoundException (404) for an unknown import */
    public ImportJobView job(UUID id) {
        ImportJob job = require(id);
        List<String> unknown = rows
                .findAllByImportJobIdAndRowStatusOrderByLineNumberAsc(id, ImportRowStatus.INVALID).stream()
                .map(row -> codec.read(row).unknownStatus())
                .filter(Objects::nonNull)
                .distinct().toList();
        return ImportViews.job(job, rows.count(id), unknown);
    }

    /**
     * The rows in file order.
     *
     * @param status {@link ImportRowStatus} name, or null for all
     * @param kind   {@link ImportChangeKind} name, or null for all
     */
    public Page<ImportRowView> rows(UUID id, String status, String kind, int page, int size) {
        require(id);
        Specification<ImportJobRow> filter = (row, query, sql) -> sql.equal(row.get("importJobId"), id);
        if (status != null) {
            ImportRowStatus wanted = ImportRowStatus.valueOf(status);
            filter = filter.and((row, query, sql) -> sql.equal(row.get("rowStatus"), wanted));
        }
        if (kind != null) {
            ImportChangeKind wanted = ImportChangeKind.valueOf(kind);
            filter = filter.and((row, query, sql) -> sql.equal(row.get("changeKind"), wanted));
        }
        return rows.findAll(filter, PageRequest.of(page, size, Sort.by("lineNumber")))
                .map(row -> ImportViews.row(row, codec.read(row)));
    }

    private ImportJob require(UUID id) {
        return jobs.findById(id).orElseThrow(() -> NotFoundException.of("Import", id));
    }
}
