package com.itsupport.commandcenter.importexport.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import com.itsupport.commandcenter.importexport.application.port.ExportFileWriter;
import com.itsupport.commandcenter.importexport.application.port.ExportFileWriter.Row;
import com.itsupport.commandcenter.importexport.domain.ImportColumn;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

/** TASK-046: the two export files, read back as a person or the import would. All data is invented. */
class ExportFileWritersTest {

    private static final LocalDateTime RECEIVED = LocalDateTime.of(2026, 12, 3, 14, 5, 9);
    private static final List<String> TITLES = Stream.of(ImportColumn.values()).map(ImportColumn::title).toList();

    private final ExportFileWriter csv = new CsvExportFileWriter();
    private final ExportFileWriter xlsx = new XlsxExportFileWriter();

    @Test
    void shouldWriteCsvThatExcelOpensWithAccentsAndColumns() {
        String text = new String(csv.write(List.of(row(Map.of(ImportColumn.SUBJECT, "Impressão; \"não\" sai")))),
                StandardCharsets.UTF_8);
        assertThat(text).startsWith("\uFEFFNº do Incidente / Pedido;Data de Criação;Estado;").endsWith("\r\n");
        assertThat(text).contains("I1;03/12/2026 14:05:09;;;\"Impressão; \"\"não\"\" sai\";");
        assertThat(new CsvImportFileReader().read(text.getBytes(StandardCharsets.UTF_8), 10)).hasSize(2)
                .first().extracting(row -> row.cells()).isEqualTo(TITLES);
    }

    @Test
    void shouldWriteDatesAsDatesAndEverythingElseAsText() throws IOException {
        XSSFSheet sheet = sheet(row(Map.of(ImportColumn.PRIORITY, "3")));
        assertThat(cells(sheet, 0)).extracting(Cell::getStringCellValue).containsExactlyElementsOf(TITLES);
        Cell date = sheet.getRow(1).getCell(ImportColumn.RECEIVED_AT.ordinal());
        assertThat(DateUtil.isCellDateFormatted(date)).isTrue();
        assertThat(date.getLocalDateTimeCellValue()).isEqualTo(RECEIVED);
        assertThat(sheet.getRow(1).getCell(ImportColumn.PRIORITY.ordinal()).getCellType()).isEqualTo(CellType.STRING);
    }

    @Test
    void shouldWriteAWorkbookThatTheImportReads() {
        List<String> cells = new XlsxImportFileReader().read(
                xlsx.write(List.of(row(Map.of(ImportColumn.SUBJECT, "=1\nnão")))), 10).get(1).cells();
        assertThat(cells).startsWith("I1", "2026-12-03T14:05:09").contains("'=1\nnão");
    }

    /** AC-1: in every text column, whichever character starts the formula. */
    @Test
    void shouldEscapeFormulasInEveryColumnOfBothFiles() throws IOException {
        for (String formula : List.of("=1+1", "+1", "-1", "@SUM(A1)")) {
            Map<ImportColumn, String> texts = new EnumMap<>(ImportColumn.class);
            for (ImportColumn column : ImportColumn.values()) {
                if (column != ImportColumn.RECEIVED_AT) {
                    texts.put(column, formula);
                }
            }
            Row row = new Row(RECEIVED, texts);
            List<String> cells = new CsvImportFileReader().read(csv.write(List.of(row)), 10).get(1).cells();
            assertThat(cells).hasSize(13).filteredOn(("'" + formula)::equals).hasSize(12);
            assertThat(cells(sheet(row), 1)).filteredOn(cell -> cell.getCellType() == CellType.STRING)
                    .hasSize(12).allMatch(cell -> cell.getStringCellValue().equals("'" + formula));
        }
    }

    @Test
    void shouldShortenTextThatExcelCannotHold() throws IOException {
        String text = sheet(row(Map.of(ImportColumn.ADDITIONAL_INFO, "x".repeat(40_000)))).getRow(1)
                .getCell(ImportColumn.ADDITIONAL_INFO.ordinal()).getStringCellValue();
        assertThat(text).hasSize(32_767).endsWith("x…");
    }

    private static Row row(Map<ImportColumn, String> texts) {
        Map<ImportColumn, String> all = new EnumMap<>(Map.of(ImportColumn.REFERENCE, "I1"));
        all.putAll(texts);
        return new Row(RECEIVED, all);
    }

    private static List<Cell> cells(XSSFSheet sheet, int row) {
        List<Cell> cells = new ArrayList<>();
        sheet.getRow(row).forEach(cells::add);
        return cells;
    }

    private XSSFSheet sheet(Row row) throws IOException {
        try (XSSFWorkbook book = new XSSFWorkbook(new ByteArrayInputStream(xlsx.write(List.of(row))))) {
            return book.getSheetAt(0);
        }
    }
}
