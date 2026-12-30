-- TASK-056: Error photos in the analysis (Oracle equivalent of the PostgreSQL migration).

ALTER TABLE ticket_attachments ADD affected_application VARCHAR2(255 CHAR);
ALTER TABLE ticket_attachments ADD screen_label         VARCHAR2(255 CHAR);
ALTER TABLE ticket_attachments ADD extracted_text       CLOB;
