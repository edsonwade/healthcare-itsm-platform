package com.itsupport.commandcenter.importexport.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.itsupport.commandcenter.importexport.application.port.ImportFileReader;
import com.itsupport.commandcenter.importexport.application.port.ImportFileReader.Row;
import com.itsupport.commandcenter.shared.error.DomainRuleViolationException;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** TASK-045: the three file readers, with ordinary, broken and hostile files. All data is invented. */
class ImportFileReadersTest {

    private static final String TITLES = "Nº do Incidente / Pedido%sAssunto%sPrioridade";

    private final ImportFileReader csv = new CsvImportFileReader();
    private final ImportFileReader json = new JsonImportFileReader();
    private final ImportFileReader xlsx = new XlsxImportFileReader();

    // ---------------------------------------------------------------- CSV

    @ParameterizedTest
    @ValueSource(strings = {";", ",", "\t", "|"})
    void shouldFindTheSeparatorOfACsvFile(String separator) {
        String text = TITLES.replace("%s", separator) + "\r\nI1" + separator + "\"One, two; three | four\"" + separator
                + "3\r\n";
        assertThat(csv.read(utf8(text), 10)).containsExactly(
                new Row(1, List.of("Nº do Incidente / Pedido", "Assunto", "Prioridade")),
                new Row(2, List.of("I1", "One, two; three | four", "3")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"UTF-8", "windows-1252", "UTF-16"})
    void shouldReadAccentsInTheEncodingsOfficeProgramsWrite(String charset) {
        String text = "Nº do Incidente / Pedido;Assunto\nI1;Impressão não sai\n";
        List<Row> rows = csv.read(text.getBytes(Charset.forName(charset)), 10);
        assertThat(rows.get(0).cells()).containsExactly("Nº do Incidente / Pedido", "Assunto");
        assertThat(rows.get(1).cells()).containsExactly("I1", "Impressão não sai");
    }

    @Test
    void shouldDropTheByteOrderMarkBlankRowsAndKeepLineNumbers() {
        List<Row> rows = csv.read(utf8("\uFEFFNº do Pedido;Assunto\n\n;\nI1;\"two\nlines\"\nI2;x\n"), 10);
        assertThat(rows).extracting(Row::line).containsExactly(1, 4, 5);
        assertThat(rows.get(0).cells().get(0)).isEqualTo("Nº do Pedido");
        assertThat(rows.get(1).cells().get(1)).isEqualTo("two\nlines");
    }

    @Test
    void shouldRefuseCsvFilesThatAreBrokenBinaryOrTooLarge() {
        refused(csv, utf8("Nº do Pedido;Assunto\nI1;\"never closed"), 10, "quotation marks");
        refused(csv, new byte[] {'a', 0, 'b'}, 10, "not a text file");
        refused(csv, utf8("Nº do Pedido\nI1\nI2\n"), 2, "too many rows");
        refused(csv, utf8(String.join(";", Collections.nCopies(201, "x"))), 10, "200 columns");
    }

    // ---------------------------------------------------------------- JSON

    @Test
    void shouldReadAListOfRecordsAlsoInsideAnObject() {
        String records = "[{\"Assunto\":\"VPN\",\"Prioridade\":3},"
                + "{\"Assunto\":null,\"Prioridade\":2.50,\"Entidade\":\"Lab\",\"extra\":{\"a\":1}}]";
        List<Row> expected = List.of(new Row(0, List.of("Assunto", "Prioridade", "Entidade", "extra")),
                new Row(1, List.of("VPN", "3", "", "")), new Row(2, List.of("", "2.50", "Lab", "")));
        assertThat(json.read(utf8(records), 10)).isEqualTo(expected);
        assertThat(json.read(utf8("{\"total\":2,\"rows\":" + records + "}"), 10)).isEqualTo(expected);
    }

    @Test
    void shouldRefuseOtherJson() {
        refused(json, utf8("[{\"a\":1}"), 10, "not valid JSON");
        refused(json, utf8("[] trailing"), 10, "not valid JSON");
        refused(json, utf8(""), 10, "one list of records");
        refused(json, utf8("[1,2]"), 10, "one list of records");
        refused(json, utf8("{\"a\":[],\"b\":[]}"), 10, "one list of records");
        refused(json, utf8("[{\"Assunto\":{\"text\":\"x\"}}]"), 10, "not a simple value");
        refused(json, utf8("[{\"a\":1},{\"a\":2}]"), 2, "too many rows");
        // Nested thousands of levels deep: refused, no stack overflow.
        refused(json, utf8("[".repeat(100_000)), 10, "not valid JSON");
    }

    // ---------------------------------------------------------------- Excel

    @Test
    void shouldReadTextNumbersDatesAndStoredFormulaValues() throws IOException {
        byte[] file = workbook(book -> {
            XSSFSheet sheet = book.createSheet("Lista");
            sheet.createRow(0).createCell(0).setCellValue("Relatório");
            var titles = sheet.createRow(2);
            titles.createCell(0).setCellValue("Nº do Incidente / Pedido");
            titles.createCell(3).setCellValue("Data de Criação");
            var row = sheet.createRow(4);
            row.createCell(0).setCellValue(260112345678d);
            row.createCell(1).setCellValue(3);
            // The stored result differs from the formula's, so an evaluation would show.
            row.createCell(2).setCellFormula("1+1");
            row.getCell(2).setCellValue(7);
            CellStyle dates = book.createCellStyle();
            dates.setDataFormat(book.createDataFormat().getFormat("dd/mm/yy hh:mm"));
            var date = row.createCell(3);
            date.setCellStyle(dates);
            date.setCellValue(LocalDateTime.of(2026, 12, 3, 14, 5));
            row.createCell(5).setCellValue("=HYPERLINK(\"http://example.test\")");
            book.createSheet("Outra").createRow(0).createCell(0).setCellValue("not read");
        });
        assertThat(xlsx.read(file, 10)).containsExactly(
                new Row(1, List.of("Relatório")),
                new Row(3, List.of("Nº do Incidente / Pedido", "", "", "Data de Criação")),
                new Row(5, List.of("260112345678", "3", "7","2026-12-03T14:05", "",
                        "=HYPERLINK(\"http://example.test\")")));
    }

    @Test
    void shouldCountDaysFrom1904WhenTheWorkbookDoes() throws IOException {
        byte[] file = workbook(book -> {
            book.getCTWorkbook().addNewWorkbookPr().setDate1904(true);
            CellStyle dates = book.createCellStyle();
            dates.setDataFormat((short) 14);
            var cell = book.createSheet().createRow(0).createCell(0);
            cell.setCellStyle(dates);
            cell.setCellValue(1d);
        });
        assertThat(xlsx.read(file, 10).get(0).cells()).containsExactly("1904-01-02T00:00");
    }

    @Test
    void shouldRefuseFilesThatAreNotWorkbooksOrPassTheLimits() throws IOException {
        refused(xlsx, utf8("Nº do Pedido;Assunto"), 10, "not a readable Excel");
        refused(xlsx, zip("word/document.xml", 10), 10, "not a readable Excel");
        refused(xlsx, zip("xl/workbook.xml", 10), 10, "not a readable Excel");
        refused(xlsx, workbook(book -> {
            XSSFSheet sheet = book.createSheet();
            sheet.createRow(0).createCell(0).setCellValue("a");
            sheet.createRow(1).createCell(0).setCellValue("b");
        }), 1, "too many rows");
        refused(xlsx, workbook(book -> book.createSheet().createRow(0).createCell(200).setCellValue("a")), 10,
                "200 columns");
    }

    @Test
    void shouldRefuseASmallFileThatUnpacksToAnEnormousOne() throws IOException {
        byte[] bomb = zip("xl/workbook.xml", XlsxImportFileReader.MAX_UNPACKED_BYTES + 1);
        assertThat(bomb.length).isLessThan(1024 * 1024);
        refused(xlsx, bomb, 10, "too large once unpacked");
    }

    // ---------------------------------------------------------------- helpers

    private static void refused(ImportFileReader reader, byte[] content, int maxRows, String message) {
        assertThatThrownBy(() -> reader.read(content, maxRows))
                .isInstanceOf(DomainRuleViolationException.class).hasMessageContaining(message);
    }

    private static byte[] utf8(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] workbook(Consumer<XSSFWorkbook> content) throws IOException {
        try (XSSFWorkbook book = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            content.accept(book);
            book.write(out);
            return out.toByteArray();
        }
    }

    private static byte[] zip(String entry, long size) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            zip.putNextEntry(new ZipEntry(entry));
            byte[] block = new byte[64 * 1024];
            for (long left = size; left > 0; left -= block.length) {
                zip.write(block, 0, (int) Math.min(left, block.length));
            }
            zip.closeEntry();
        }
        return out.toByteArray();
    }
}
