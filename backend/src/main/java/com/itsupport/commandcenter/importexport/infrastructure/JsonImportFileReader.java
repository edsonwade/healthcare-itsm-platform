package com.itsupport.commandcenter.importexport.infrastructure;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.cfg.JsonNodeFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.itsupport.commandcenter.importexport.application.port.ImportFileReader;
import com.itsupport.commandcenter.importexport.domain.ImportColumn;
import com.itsupport.commandcenter.importexport.domain.ImportFileType;
import com.itsupport.commandcenter.shared.error.DomainRuleViolationException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * JSON: a list of records, or an object with exactly one list of records inside. The names of a
 * record's values are the column titles; the line of a record is its position in the list.
 */
@Component
class JsonImportFileReader implements ImportFileReader {

    private static final ObjectMapper JSON = JsonMapper.builder()
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            // Numbers as written: a release 2.50 is not 2.5.
            .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
            .disable(JsonNodeFeature.STRIP_TRAILING_BIGDECIMAL_ZEROES)
            .build();

    @Override
    public ImportFileType type() {
        return ImportFileType.JSON;
    }

    @Override
    public List<Row> read(byte[] content, int maxRows) {
        JsonNode records = records(parse(FileText.decode(content)));
        if (records.size() >= maxRows) {
            throw ImportFileReader.tooManyRows();
        }
        Set<String> titles = new LinkedHashSet<>();
        for (JsonNode item : records) {
            if (!item.isObject()) {
                throw notRecords();
            }
            item.fieldNames().forEachRemaining(titles::add);
            if (titles.size() > MAX_COLUMNS) {
                throw ImportFileReader.tooManyColumns();
            }
        }
        List<Row> rows = new ArrayList<>(records.size() + 1);
        rows.add(new Row(0, List.copyOf(titles)));
        int line = 0;
        for (JsonNode item : records) {
            line++;
            List<String> cells = new ArrayList<>(titles.size());
            for (String title : titles) {
                cells.add(text(item.get(title), title, line));
            }
            Row row = new Row(line, cells);
            if (!row.isBlank()) {
                rows.add(row);
            }
        }
        return rows;
    }

    private static JsonNode parse(String text) {
        try {
            return JSON.readTree(text);
        } catch (JsonProcessingException invalid) {
            throw new DomainRuleViolationException("The file is not valid JSON.");
        }
    }

    private static JsonNode records(JsonNode root) {
        if (root.isArray()) {
            return root;
        }
        List<JsonNode> lists = new ArrayList<>();
        if (root.isObject()) {
            root.forEach(value -> {
                if (value.isArray()) {
                    lists.add(value);
                }
            });
        }
        if (lists.size() != 1) {
            throw notRecords();
        }
        return lists.get(0);
    }

    private static String text(JsonNode value, String title, int line) {
        if (value == null || value.isNull()) {
            return "";
        }
        if (value.isBigDecimal()) {
            return value.decimalValue().toPlainString();
        }
        if (value.isValueNode()) {
            return value.asText();
        }
        if (ImportColumn.of(title).isPresent()) {
            throw new DomainRuleViolationException("Record " + line + ": '" + title + "' is not a simple value.");
        }
        return "";
    }

    private static DomainRuleViolationException notRecords() {
        return new DomainRuleViolationException("The JSON file must hold one list of records.");
    }
}
