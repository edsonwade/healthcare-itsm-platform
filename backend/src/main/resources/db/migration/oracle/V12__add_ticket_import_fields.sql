-- V12 ticket import (TASK-045): the six columns of the EasyVista list tickets had no place for, JSON
-- as an import file type, and what each previewed row would do to the stored tickets.
-- Paired with db/migration/postgresql/V12__add_ticket_import_fields.sql.
-- Existing rows keep every value; the new columns are optional and start empty.

ALTER TABLE tickets ADD (
    requester_email     VARCHAR2(254 CHAR),
    entity_name         VARCHAR2(255 CHAR),
    -- The name as the file has it; not linked to the application's analysts.
    support_technician  VARCHAR2(150 CHAR),
    -- The delay indicator as the file has it; the deadline itself is computed by the sla module.
    delay_state         VARCHAR2(50 CHAR),
    release_number      VARCHAR2(100 CHAR),
    additional_info     CLOB
);

ALTER TABLE import_jobs DROP CONSTRAINT ck_import_jobs_file_type;
ALTER TABLE import_jobs ADD CONSTRAINT ck_import_jobs_file_type CHECK (file_type IN ('CSV', 'XLSX', 'JSON'));

ALTER TABLE import_job_rows ADD (change_kind VARCHAR2(30 CHAR));
ALTER TABLE import_job_rows ADD CONSTRAINT ck_import_rows_kind CHECK (change_kind IN
    ('NEW', 'REOPENED', 'CHANGED', 'UNCHANGED'));
