package com.itsupport.commandcenter.importexport.application;

import com.itsupport.commandcenter.importexport.application.port.ImportFileReader;
import com.itsupport.commandcenter.importexport.application.port.ImportFileReader.Row;
import com.itsupport.commandcenter.importexport.domain.ImportColumn;
import com.itsupport.commandcenter.importexport.domain.SpreadsheetText;
import com.itsupport.commandcenter.shared.error.DomainRuleViolationException;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The data rows of a file with their cells matched to the known columns. The titles are the first
 * row that has the reference column; anything above it is a report title and is left out.
 */
record ImportTable(List<Record> records) {

    record Record(int line, Map<ImportColumn, String> cells) {
    }

    /**
     * @throws DomainRuleViolationException (422) when a required column is missing, a column appears
     *                                      twice, or there are no rows or too many
     */
    static ImportTable of(List<Row> rows, int maxRows) {
        int titles = titlesIndex(rows);
        Map<ImportColumn, Integer> positions = positions(rows.get(titles).cells());
        List<Row> data = rows.subList(titles + 1, rows.size());
        if (data.isEmpty()) {
            throw new DomainRuleViolationException("The file has no rows below the column titles.");
        }
        if (data.size() > maxRows) {
            throw new DomainRuleViolationException("The file has more than " + maxRows
                    + " rows. Split it and import the parts.");
        }
        return new ImportTable(data.stream().map(row -> new Record(row.line(), cells(row, positions))).toList());
    }

    private static int titlesIndex(List<Row> rows) {
        for (int i = 0; i < Math.min(rows.size(), ImportFileReader.TITLE_SEARCH_ROWS); i++) {
            if (rows.get(i).cells().stream().anyMatch(cell -> ImportColumn.of(cell)
                    .filter(column -> column == ImportColumn.REFERENCE).isPresent())) {
                return i;
            }
        }
        throw new DomainRuleViolationException("The column '" + ImportColumn.REFERENCE.title()
                + "' was not found. The first row must have the column titles.");
    }

    private static Map<ImportColumn, Integer> positions(List<String> titles) {
        Map<ImportColumn, Integer> positions = new EnumMap<>(ImportColumn.class);
        for (int i = 0; i < titles.size(); i++) {
            Optional<ImportColumn> column = ImportColumn.of(titles.get(i));
            if (column.isPresent() && positions.putIfAbsent(column.get(), i) != null) {
                throw new DomainRuleViolationException("The column '" + column.get().title() + "' appears twice.");
            }
        }
        List<String> missing = Stream.of(ImportColumn.values())
                .filter(column -> column.required() && !positions.containsKey(column))
                .map(ImportColumn::title).toList();
        if (!missing.isEmpty()) {
            throw new DomainRuleViolationException("Missing columns: "
                    + missing.stream().collect(Collectors.joining("', '", "'", "'")) + ".");
        }
        return positions;
    }

    private static Map<ImportColumn, String> cells(Row row, Map<ImportColumn, Integer> positions) {
        Map<ImportColumn, String> cells = new EnumMap<>(ImportColumn.class);
        positions.forEach((column, index) -> {
            String text = index < row.cells().size() ? clean(column, row.cells().get(index)) : "";
            if (!text.isEmpty()) {
                cells.put(column, text);
            }
        });
        return cells;
    }

    /**
     * No control characters; line breaks stay only in the free text. The apostrophe an export puts
     * before a possible formula is taken away, so an exported file changes nothing when read back.
     */
    private static String clean(ImportColumn column, String text) {
        String spaced = column == ImportColumn.ADDITIONAL_INFO ? text : text.replaceAll("[\\r\\n\\t]+", " ");
        return SpreadsheetText.unescape(spaced.replaceAll("[\\p{Cntrl}&&[^\\n\\t]]", "").strip()).strip();
    }
}
