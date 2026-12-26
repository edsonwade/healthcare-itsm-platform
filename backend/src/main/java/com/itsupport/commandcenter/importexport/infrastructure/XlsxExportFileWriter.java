package com.itsupport.commandcenter.importexport.infrastructure;

import com.itsupport.commandcenter.importexport.application.port.ExportFileWriter;
import com.itsupport.commandcenter.importexport.domain.ExportFileType;
import com.itsupport.commandcenter.importexport.domain.ImportColumn;
import com.itsupport.commandcenter.shared.error.StorageException;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import org.apache.commons.compress.archivers.zip.Zip64Mode;
import org.apache.poi.ss.SpreadsheetVersion;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import org.springframework.stereotype.Component;

/**
 * Excel workbook with one sheet (Apache POI in streaming mode, ADR-012). Every cell is text, except the
 * creation date, which is a date Excel can sort; there are no formulas.
 */
@Component
class XlsxExportFileWriter implements ExportFileWriter {

    private static final int ROWS_IN_MEMORY = 100;
    private static final int MAX_TEXT = SpreadsheetVersion.EXCEL2007.getMaxTextLength();
    /** POI counts column widths in 1/256 of a character. */
    private static final int CHARACTER = 256;

    @Override
    public ExportFileType type() {
        return ExportFileType.XLSX;
    }

    @Override
    public byte[] write(List<Row> rows) {
        try (SXSSFWorkbook book = new SXSSFWorkbook(ROWS_IN_MEMORY);
                ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            // POI's default, Zip64 always, gives files that java.util.zip (the import) cannot read.
            book.setZip64Mode(Zip64Mode.AsNeeded);
            Sheet sheet = book.createSheet("Tickets");
            sheet.createFreezePane(0, 1);
            writeTitles(book, sheet);
            CellStyle date = book.createCellStyle();
            date.setDataFormat(book.createDataFormat().getFormat("dd/mm/yyyy hh:mm:ss"));
            for (int i = 0; i < rows.size(); i++) {
                writeRow(sheet.createRow(i + 1), rows.get(i), date);
            }
            book.write(out);
            return out.toByteArray();
        } catch (IOException failed) {
            throw new StorageException(failed, "export.write.failed");
        }
    }

    private static void writeTitles(Workbook book, Sheet sheet) {
        Font bold = book.createFont();
        bold.setBold(true);
        CellStyle style = book.createCellStyle();
        style.setFont(bold);
        org.apache.poi.ss.usermodel.Row titles = sheet.createRow(0);
        for (ImportColumn column : ImportColumn.values()) {
            sheet.setColumnWidth(column.ordinal(), (column == ImportColumn.SUBJECT ? 50 : 24) * CHARACTER);
            Cell cell = titles.createCell(column.ordinal());
            cell.setCellValue(column.title());
            cell.setCellStyle(style);
        }
    }

    private static void writeRow(org.apache.poi.ss.usermodel.Row target, Row row, CellStyle date) {
        Cell receivedAt = target.createCell(ImportColumn.RECEIVED_AT.ordinal());
        receivedAt.setCellValue(row.receivedAt());
        receivedAt.setCellStyle(date);
        row.texts().forEach((column, text) -> target.createCell(column.ordinal()).setCellValue(
                text.length() <= MAX_TEXT ? text : text.substring(0, MAX_TEXT - 1) + "…"));
    }
}
