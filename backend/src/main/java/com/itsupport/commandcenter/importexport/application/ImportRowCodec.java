package com.itsupport.commandcenter.importexport.application;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.itsupport.commandcenter.importexport.domain.ImportJobRow;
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
            throw new IllegalStateException("An import row could not be written", impossible);
        }
    }

    ImportRowValues read(ImportJobRow row) {
        try {
            return json.readValue(row.getRawValues(), ImportRowValues.class);
        } catch (JsonProcessingException corrupt) {
            // Without the cause: its message quotes the row's text.
            throw new IllegalStateException("Import row " + row.getId() + " cannot be read");
        }
    }
}
