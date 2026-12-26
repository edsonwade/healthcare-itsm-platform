package com.itsupport.commandcenter.importexport.application;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.itsupport.commandcenter.importexport.domain.ImportJobRow;
import com.itsupport.commandcenter.shared.error.InvalidStateException;
import org.springframework.stereotype.Component;

/** Writes and reads {@link ImportRowValues} as the JSON text of a stored row. */
@Component
class ImportRowCodec {

    private final ObjectMapper json;

    ImportRowCodec(ObjectMapper json) {
        this.json = json;
    }

    String write(ImportRowValues values) {
        try {
            return json.writeValueAsString(values);
        } catch (JsonProcessingException impossible) {
            throw new InvalidStateException(impossible, "import.row.unwritable");
        }
    }

    ImportRowValues read(ImportJobRow row) {
        try {
            return json.readValue(row.getRawValues(), ImportRowValues.class);
        } catch (JsonProcessingException corrupt) {
            // Without the cause: its message quotes the row's text.
            throw new InvalidStateException("import.row.unreadable", row.getId());
        }
    }
}
