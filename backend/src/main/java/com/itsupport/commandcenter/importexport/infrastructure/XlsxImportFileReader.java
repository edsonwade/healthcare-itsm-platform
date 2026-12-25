package com.itsupport.commandcenter.importexport.infrastructure;

import com.itsupport.commandcenter.importexport.application.port.ImportFileReader;
import com.itsupport.commandcenter.importexport.domain.ImportFileType;
import com.itsupport.commandcenter.shared.error.DomainRuleViolationException;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import javax.xml.parsers.ParserConfigurationException;
import org.apache.poi.openxml4j.exceptions.OpenXML4JException;
import org.apache.poi.openxml4j.opc.OPCPackage;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.util.CellReference;
import org.apache.poi.util.XMLHelper;
import org.apache.poi.xssf.eventusermodel.ReadOnlySharedStringsTable;
import org.apache.poi.xssf.eventusermodel.XSSFReader;
import org.apache.poi.xssf.eventusermodel.XSSFSheetXMLHandler;
import org.apache.poi.xssf.eventusermodel.XSSFSheetXMLHandler.SheetContentsHandler;
import org.apache.poi.xssf.usermodel.XSSFComment;
import org.springframework.stereotype.Component;
import org.xml.sax.Attributes;
import org.xml.sax.ContentHandler;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.XMLReader;
import org.xml.sax.helpers.DefaultHandler;

/**
 * First sheet of an Excel workbook (Apache POI in streaming mode, ADR-012). Formulas are never
 * evaluated: the value Excel stored is read. The unpacked size is measured before POI opens the file,
 * so a small file that expands enormously is refused.
 */
@Component
class XlsxImportFileReader implements ImportFileReader {

    static final long MAX_UNPACKED_BYTES = 100L * 1024 * 1024;
    private static final int MAX_ENTRIES = 1000;

    @Override
    public ImportFileType type() {
        return ImportFileType.XLSX;
    }

    @Override
    public List<Row> read(byte[] content, int maxRows) {
        requireWorkbook(content);
        try (OPCPackage file = OPCPackage.open(new ByteArrayInputStream(content))) {
            XSSFReader workbook = new XSSFReader(file);
            Iterator<InputStream> sheets = workbook.getSheetsData();
            if (!sheets.hasNext()) {
                return List.of();
            }
            RowCollector rows = new RowCollector(maxRows);
            try (InputStream sheet = sheets.next()) {
                parse(sheet, new XSSFSheetXMLHandler(workbook.getStylesTable(), null,
                        new ReadOnlySharedStringsTable(file), rows, new IsoFormatter(startsIn1904(workbook)), false));
            }
            return rows.rows;
        } catch (DomainRuleViolationException limit) {
            throw limit;
        } catch (IOException | OpenXML4JException | SAXException | ParserConfigurationException
                | RuntimeException broken) {
            throw unreadable();
        }
    }

    private static void requireWorkbook(byte[] content) {
        boolean workbook = false;
        long unpacked = 0;
        int entries = 0;
        byte[] buffer = new byte[8192];
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(content))) {
            for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                workbook |= "xl/workbook.xml".equals(entry.getName());
                for (int read = zip.read(buffer); read >= 0; read = zip.read(buffer)) {
                    unpacked += read;
                    if (unpacked > MAX_UNPACKED_BYTES) {
                        throw new DomainRuleViolationException("The Excel file is too large once unpacked.");
                    }
                }
                if (++entries > MAX_ENTRIES) {
                    throw unreadable();
                }
            }
        } catch (IOException | IllegalArgumentException broken) {
            throw unreadable();
        }
        if (!workbook) {
            throw unreadable();
        }
    }

    /** Whether the workbook counts days from 1904 (old Mac files) and not from 1900. */
    private static boolean startsIn1904(XSSFReader workbook)
            throws IOException, OpenXML4JException, SAXException, ParserConfigurationException {
        boolean[] found = new boolean[1];
        try (InputStream data = workbook.getWorkbookData()) {
            parse(data, new DefaultHandler() {
                @Override
                public void startElement(String uri, String localName, String qName, Attributes attributes) {
                    if ("workbookPr".equals(localName)) {
                        String value = attributes.getValue("date1904");
                        found[0] = "1".equals(value) || "true".equals(value);
                    }
                }
            });
        }
        return found[0];
    }

    /** POI's own XML reader: no external entities, no document type. */
    private static void parse(InputStream xml, ContentHandler handler)
            throws IOException, SAXException, ParserConfigurationException {
        XMLReader reader = XMLHelper.newXMLReader();
        reader.setContentHandler(handler);
        reader.parse(new InputSource(xml));
    }

    private static DomainRuleViolationException unreadable() {
        return new DomainRuleViolationException("The file is not a readable Excel workbook (.xlsx).");
    }

    /** Dates in ISO format and numbers in full, whatever the cell's display format is. */
    private static final class IsoFormatter extends DataFormatter {

        private final boolean from1904;

        IsoFormatter(boolean from1904) {
            super(Locale.ROOT);
            this.from1904 = from1904;
        }

        @Override
        public String formatRawCellContents(double value, int formatIndex, String format, boolean ignored) {
            if (DateUtil.isADateFormat(formatIndex, format) && DateUtil.isValidExcelDate(value)) {
                return DateUtil.getLocalDateTime(value, from1904, true).toString();
            }
            return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
        }
    }

    private static final class RowCollector implements SheetContentsHandler {

        private final int maxRows;
        private final List<Row> rows = new ArrayList<>();
        private List<String> cells = new ArrayList<>();

        RowCollector(int maxRows) {
            this.maxRows = maxRows;
        }

        @Override
        public void startRow(int rowNumber) {
            cells = new ArrayList<>();
        }

        @Override
        public void cell(String reference, String value, XSSFComment comment) {
            if (value == null || value.isEmpty()) {
                return;
            }
            int column = reference == null ? cells.size() : new CellReference(reference).getCol();
            if (column >= MAX_COLUMNS) {
                throw ImportFileReader.tooManyColumns();
            }
            while (cells.size() < column) {
                cells.add("");
            }
            cells.add(value);
        }

        @Override
        public void endRow(int rowNumber) {
            Row row = new Row(rowNumber + 1, cells);
            if (row.isBlank()) {
                return;
            }
            if (rows.size() == maxRows) {
                throw ImportFileReader.tooManyRows();
            }
            rows.add(row);
        }
    }
}
