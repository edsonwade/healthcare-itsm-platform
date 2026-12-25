package com.itsupport.commandcenter.importexport.application;

import com.itsupport.commandcenter.importexport.domain.ImportColumn;
import java.util.List;
import java.util.Map;

/**
 * A row as it is stored between preview and confirmation (JSON in {@code import_job_rows.raw_values}).
 *
 * @param cells         text per column, as the file has it; empty cells are left out
 * @param timeZone      zone of the file's dates
 * @param status        ticket status the file's status stands for; null when the file has none or it
 *                      is not known yet
 * @param changedFields ticket fields the row changes
 */
public record ImportRowValues(Map<ImportColumn, String> cells, String timeZone, String status,
        List<String> changedFields) {

    public ImportRowValues {
        cells = Map.copyOf(cells);
        changedFields = changedFields == null ? List.of() : List.copyOf(changedFields);
    }

    public String cell(ImportColumn column) {
        return cells.get(column);
    }

    /** The file's status, when nobody said yet what it stands for; null otherwise. */
    public String unknownStatus() {
        return status == null ? cell(ImportColumn.STATUS) : null;
    }

    ImportRowValues withStatus(String status) {
        return new ImportRowValues(cells, timeZone, status, changedFields);
    }

    ImportRowValues withChangedFields(List<String> fields) {
        return new ImportRowValues(cells, timeZone, status, fields);
    }
}
