package com.itsupport.commandcenter.importexport.application.port;

import com.itsupport.commandcenter.importexport.domain.ExportFileType;
import com.itsupport.commandcenter.importexport.domain.ImportColumn;
import com.itsupport.commandcenter.importexport.domain.SpreadsheetText;
import java.time.LocalDateTime;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Port: writes rows as one kind of file. Implemented in {@code importexport.infrastructure}. */
public interface ExportFileWriter {

    /**
     * One ticket. The texts are escaped here, so no writer can leave a formula in.
     *
     * @param receivedAt creation date in the time zone of the file
     * @param texts      every other column; one without a value may be null or missing
     */
    record Row(LocalDateTime receivedAt, Map<ImportColumn, String> texts) {
        public Row {
            Map<ImportColumn, String> safe = new EnumMap<>(ImportColumn.class);
            texts.forEach((column, text) -> {
                if (text != null) {
                    safe.put(column, SpreadsheetText.escape(text));
                }
            });
            texts = safe;
        }
    }

    ExportFileType type();

    /** The 13 column titles, then the rows in their order. */
    byte[] write(List<Row> rows);
}
