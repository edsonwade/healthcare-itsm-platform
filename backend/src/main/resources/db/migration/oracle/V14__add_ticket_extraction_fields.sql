-- V14 text extraction (TASK-054): affected application and original pasted text.
-- Paired with db/migration/postgresql/V14__add_ticket_extraction_fields.sql.
-- Existing rows keep every value; the new columns are optional and start empty.

ALTER TABLE tickets ADD (
    affected_application VARCHAR2(255 CHAR),
    pasted_text          CLOB
);
