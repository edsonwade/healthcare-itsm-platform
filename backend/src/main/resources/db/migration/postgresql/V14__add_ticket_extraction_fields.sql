-- V14 text extraction (TASK-054): affected application and original pasted text.
-- Paired with db/migration/oracle/V14__add_ticket_extraction_fields.sql.
-- Existing rows keep every value; the new columns are optional and start empty.

ALTER TABLE tickets
    ADD COLUMN affected_application varchar(255),
    ADD COLUMN pasted_text          text;
