package com.itsupport.commandcenter.importexport.domain;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ImportJobRowRepository
        extends JpaRepository<ImportJobRow, UUID>, JpaSpecificationExecutor<ImportJobRow> {

    /** Rows of a job with the same outcome and meaning; {@code kind} is null for invalid rows. */
    record Count(ImportRowStatus status, ImportChangeKind kind, long total) {
    }

    List<ImportJobRow> findAllByImportJobIdOrderByLineNumberAsc(UUID importJobId);

    List<ImportJobRow> findAllByImportJobIdAndRowStatusOrderByLineNumberAsc(UUID importJobId, ImportRowStatus status);

    /** At most 1000 ids: Oracle's limit for one IN list. */
    List<ImportJobRow> findAllByIdInOrderByLineNumberAsc(List<UUID> ids);

    @Query("select r.id from ImportJobRow r where r.importJobId = :job and r.rowStatus = :status"
            + " order by r.lineNumber")
    List<UUID> findIds(@Param("job") UUID importJobId, @Param("status") ImportRowStatus status);

    @Query("select new com.itsupport.commandcenter.importexport.domain.ImportJobRowRepository$Count("
            + "r.rowStatus, r.changeKind, count(r)) from ImportJobRow r where r.importJobId = :job"
            + " group by r.rowStatus, r.changeKind")
    List<Count> count(@Param("job") UUID importJobId);
}
