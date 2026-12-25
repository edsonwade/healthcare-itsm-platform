package com.itsupport.commandcenter.importexport.infrastructure;

import com.itsupport.commandcenter.importexport.application.port.ImportFileReader;
import com.itsupport.commandcenter.importexport.domain.ImportColumn;
import com.itsupport.commandcenter.importexport.domain.ImportFileType;
import com.itsupport.commandcenter.shared.error.DomainRuleViolationException;
import java.io.IOException;
import java.io.StringReader;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.stereotype.Component;

/**
 * CSV (Apache Commons CSV, ADR-012). The separator is the one that makes the most known column titles
 * appear, so a comma inside a subject does not mislead it.
 */
@Component
class CsvImportFileReader implements ImportFileReader {

    private static final char[] SEPARATORS = {';', ',', '\t', '|'};

    @Override
    public ImportFileType type() {
        return ImportFileType.CSV;
    }

    @Override
    public List<Row> read(byte[] content, int maxRows) {
        String text = FileText.decode(content);
        return parse(text, separator(text), maxRows, false);
    }

    private static char separator(String text) {
        char best = SEPARATORS[0];
        long most = 0;
        for (char separator : SEPARATORS) {
            long known;
            try {
                known = parse(text, separator, TITLE_SEARCH_ROWS, true).stream()
                        .mapToLong(row -> row.cells().stream().filter(cell -> ImportColumn.of(cell).isPresent()).count())
                        .max().orElse(0);
            } catch (DomainRuleViolationException notThisOne) {
                known = 0;
            }
            if (known > most) {
                most = known;
                best = separator;
            }
        }
        return best;
    }

    private static List<Row> parse(String text, char separator, int maxRows, boolean onlyFirstRows) {
        CSVFormat format = CSVFormat.DEFAULT.builder().setDelimiter(separator).setIgnoreEmptyLines(false).get();
        List<Row> rows = new ArrayList<>();
        try (CSVParser parser = CSVParser.parse(new StringReader(text), format)) {
            for (CSVRecord record : parser) {
                if (record.size() > MAX_COLUMNS) {
                    throw ImportFileReader.tooManyColumns();
                }
                Row row = new Row(Math.toIntExact(record.getRecordNumber()), record.toList());
                if (row.isBlank()) {
                    continue;
                }
                if (rows.size() == maxRows) {
                    if (onlyFirstRows) {
                        break;
                    }
                    throw ImportFileReader.tooManyRows();
                }
                rows.add(row);
            }
            return rows;
        } catch (IOException | UncheckedIOException | IllegalStateException broken) {
            throw new DomainRuleViolationException("The CSV file cannot be read: check its quotation marks.");
        }
    }
}
