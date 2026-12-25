package com.itsupport.commandcenter.importexport.application.port;

import com.itsupport.commandcenter.importexport.domain.ImportFileType;
import com.itsupport.commandcenter.shared.error.DomainRuleViolationException;
import java.util.List;

/** Port: turns one kind of file into rows of text. Implemented in {@code importexport.infrastructure}. */
public interface ImportFileReader {

    /** Most columns a file may have. */
    int MAX_COLUMNS = 200;
    /** Rows above the column titles (a report title, for example) that are looked through. */
    int TITLE_SEARCH_ROWS = 20;

    /**
     * @param line  row number as the user sees it: the spreadsheet row, or the record's position in JSON
     * @param cells text of each cell, never null; dates of Excel cells in ISO format
     */
    record Row(int line, List<String> cells) {
        public Row {
            cells = List.copyOf(cells);
        }

        public boolean isBlank() {
            return cells.stream().allMatch(String::isBlank);
        }
    }

    ImportFileType type();

    /**
     * Every row that is not blank, column titles included.
     *
     * @param maxRows reading stops with an error beyond this many rows
     * @throws DomainRuleViolationException (422) when the content is not a readable file of this type
     *                                      or has too many rows or columns
     */
    List<Row> read(byte[] content, int maxRows);

    static DomainRuleViolationException tooManyRows() {
        return new DomainRuleViolationException("The file has too many rows. Split it and import the parts.");
    }

    static DomainRuleViolationException tooManyColumns() {
        return new DomainRuleViolationException("The file has more than " + MAX_COLUMNS + " columns.");
    }
}
