package com.itsupport.commandcenter.importexport.infrastructure;

import com.itsupport.commandcenter.importexport.application.port.ExportFileWriter;
import com.itsupport.commandcenter.importexport.domain.ExportFileType;
import com.itsupport.commandcenter.importexport.domain.ImportColumn;
import com.itsupport.commandcenter.shared.error.StorageException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.stream.Stream;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.springframework.stereotype.Component;

/**
 * CSV (Apache Commons CSV, ADR-012) as Excel opens it in Portuguese: semicolons, and UTF-8 with a byte
 * order mark so that accents are read.
 */
@Component
class CsvExportFileWriter implements ExportFileWriter {

    private static final CSVFormat FORMAT = CSVFormat.DEFAULT.builder().setDelimiter(';').get();
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/uuuu HH:mm:ss");

    @Override
    public ExportFileType type() {
        return ExportFileType.CSV;
    }

    @Override
    public byte[] write(List<Row> rows) {
        StringBuilder text = new StringBuilder("\uFEFF");
        try (CSVPrinter printer = new CSVPrinter(text, FORMAT)) {
            printer.printRecord(Stream.of(ImportColumn.values()).map(ImportColumn::title).toList());
            for (Row row : rows) {
                printer.printRecord(Stream.of(ImportColumn.values()).map(column ->
                        column == ImportColumn.RECEIVED_AT ? DATE.format(row.receivedAt())
                                : row.texts().getOrDefault(column, "")).toList());
            }
        } catch (IOException failed) {
            throw new StorageException(failed, "export.write.failed");
        }
        return text.toString().getBytes(StandardCharsets.UTF_8);
    }
}
