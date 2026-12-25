-- V12 ticket import (TASK-045): the six columns of the EasyVista list tickets had no place for, JSON
-- as an import file type, and what each previewed row would do to the stored tickets.
-- Paired with db/migration/oracle/V12__add_ticket_import_fields.sql.
-- Existing rows keep every value; the new columns are optional and start empty.

ALTER TABLE tickets
    ADD COLUMN requester_email     varchar(254),
    ADD COLUMN entity_name         varchar(255),
    -- The name as the file has it; not linked to the application's analysts.
    ADD COLUMN support_technician  varchar(150),
    -- The delay indicator as the file has it; the deadline itself is computed by the sla module.
    ADD COLUMN delay_state         varchar(50),
    ADD COLUMN release_number      varchar(100),
    ADD COLUMN additional_info     text;

ALTER TABLE import_jobs DROP CONSTRAINT ck_import_jobs_file_type;
ALTER TABLE import_jobs ADD CONSTRAINT ck_import_jobs_file_type CHECK (file_type IN ('CSV', 'XLSX', 'JSON'));

ALTER TABLE import_job_rows ADD COLUMN change_kind varchar(30);
ALTER TABLE import_job_rows ADD CONSTRAINT ck_import_rows_kind CHECK (change_kind IN
    ('NEW', 'REOPENED', 'CHANGED', 'UNCHANGED'));
