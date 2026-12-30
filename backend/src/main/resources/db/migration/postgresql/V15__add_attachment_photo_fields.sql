-- TASK-056: Error photos in the analysis.
-- Adds the application and screen the screenshot came from, and the text that local OCR proposed
-- (confirmed by the user). All nullable: existing attachments and non-image files carry none.

ALTER TABLE ticket_attachments ADD COLUMN affected_application VARCHAR(255);
ALTER TABLE ticket_attachments ADD COLUMN screen_label         VARCHAR(255);
ALTER TABLE ticket_attachments ADD COLUMN extracted_text       TEXT;
