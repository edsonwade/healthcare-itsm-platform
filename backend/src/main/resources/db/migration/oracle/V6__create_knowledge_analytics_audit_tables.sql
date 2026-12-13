-- V6 knowledge, analytics, import/export and audit modules (Oracle 19c+ / 23ai).
-- Paired with db/migration/postgresql/V6__create_knowledge_analytics_audit_tables.sql.
-- No seed rows: metric definitions and score weights are configured by the owner (ADR-016).

CREATE TABLE knowledge_articles (
    id                   RAW(16)                   NOT NULL,
    title                VARCHAR2(255 CHAR)        NOT NULL,
    summary              VARCHAR2(1000 CHAR),
    problem              CLOB,
    root_cause           CLOB,
    solution             CLOB,
    workaround           CLOB,
    category_id          RAW(16),
    source_ticket_id     RAW(16),
    article_status       VARCHAR2(30 CHAR)         NOT NULL,
    published_at         TIMESTAMP WITH TIME ZONE,
    created_at           TIMESTAMP WITH TIME ZONE  NOT NULL,
    created_by           VARCHAR2(100 CHAR)        NOT NULL,
    updated_at           TIMESTAMP WITH TIME ZONE  NOT NULL,
    updated_by           VARCHAR2(100 CHAR)        NOT NULL,
    version              NUMBER(19)                NOT NULL,
    CONSTRAINT pk_knowledge_articles PRIMARY KEY (id),
    CONSTRAINT fk_ka_category_id FOREIGN KEY (category_id) REFERENCES ticket_categories (id),
    -- Ticket the article was created from ("create from ticket"), if any.
    CONSTRAINT fk_ka_source_ticket_id FOREIGN KEY (source_ticket_id) REFERENCES tickets (id),
    CONSTRAINT ck_ka_status CHECK (article_status IN ('DRAFT', 'PUBLISHED', 'ARCHIVED')),
    CONSTRAINT ck_ka_published CHECK (article_status <> 'PUBLISHED' OR published_at IS NOT NULL),
    CONSTRAINT ck_ka_version CHECK (version >= 0)
);

CREATE INDEX ix_ka_category_id ON knowledge_articles (category_id);
CREATE INDEX ix_ka_source_ticket_id ON knowledge_articles (source_ticket_id);

-- Join tables: the composite primary key also indexes the first column.
CREATE TABLE knowledge_article_tags (
    article_id           RAW(16)                   NOT NULL,
    tag_id               RAW(16)                   NOT NULL,
    created_at           TIMESTAMP WITH TIME ZONE  NOT NULL,
    created_by           VARCHAR2(100 CHAR)        NOT NULL,
    CONSTRAINT pk_knowledge_article_tags PRIMARY KEY (article_id, tag_id),
    CONSTRAINT fk_ka_tags_article_id FOREIGN KEY (article_id) REFERENCES knowledge_articles (id),
    CONSTRAINT fk_ka_tags_tag_id FOREIGN KEY (tag_id) REFERENCES tags (id)
);

CREATE INDEX ix_ka_tags_tag_id ON knowledge_article_tags (tag_id);

CREATE TABLE knowledge_article_tickets (
    article_id           RAW(16)                   NOT NULL,
    ticket_id            RAW(16)                   NOT NULL,
    created_at           TIMESTAMP WITH TIME ZONE  NOT NULL,
    created_by           VARCHAR2(100 CHAR)        NOT NULL,
    CONSTRAINT pk_knowledge_article_tickets PRIMARY KEY (article_id, ticket_id),
    CONSTRAINT fk_ka_tickets_article_id FOREIGN KEY (article_id) REFERENCES knowledge_articles (id),
    CONSTRAINT fk_ka_tickets_ticket_id FOREIGN KEY (ticket_id) REFERENCES tickets (id)
);

CREATE INDEX ix_ka_tickets_ticket_id ON knowledge_article_tickets (ticket_id);

-- Completes favorites (V3): the article foreign key could only be added once the table existed.
-- ix_favorites_article_id (V3) already indexes the column.
ALTER TABLE favorites ADD CONSTRAINT fk_favorites_article_id
    FOREIGN KEY (knowledge_article_id) REFERENCES knowledge_articles (id);

-- Metric definitions shown in the analytics module.
CREATE TABLE performance_metrics (
    id                   RAW(16)                   NOT NULL,
    code                 VARCHAR2(50 CHAR)         NOT NULL,
    name                 VARCHAR2(150 CHAR)        NOT NULL,
    description          VARCHAR2(1000 CHAR),
    unit                 VARCHAR2(30 CHAR)         NOT NULL,
    is_higher_better     NUMBER(1)                 NOT NULL,
    is_active            NUMBER(1)                 NOT NULL,
    created_at           TIMESTAMP WITH TIME ZONE  NOT NULL,
    created_by           VARCHAR2(100 CHAR)        NOT NULL,
    updated_at           TIMESTAMP WITH TIME ZONE  NOT NULL,
    updated_by           VARCHAR2(100 CHAR)        NOT NULL,
    version              NUMBER(19)                NOT NULL,
    CONSTRAINT pk_performance_metrics PRIMARY KEY (id),
    CONSTRAINT uk_perf_metrics_code UNIQUE (code),
    CONSTRAINT ck_perf_metrics_unit CHECK (unit IN ('PERCENT', 'SECONDS', 'COUNT', 'RATIO', 'SCORE')),
    CONSTRAINT ck_perf_metrics_higher CHECK (is_higher_better IN (0, 1)),
    CONSTRAINT ck_perf_metrics_active CHECK (is_active IN (0, 1)),
    CONSTRAINT ck_perf_metrics_version CHECK (version >= 0)
);

-- Versioned score weights (ADR-016): a change is a new row, past snapshots keep their version.
CREATE TABLE performance_score_config (
    id                   RAW(16)                   NOT NULL,
    config_version       NUMBER(10)                NOT NULL,
    sla_weight           NUMBER(5,4)               NOT NULL,
    resolution_weight    NUMBER(5,4)               NOT NULL,
    quality_weight       NUMBER(5,4)               NOT NULL,
    effectiveness_weight NUMBER(5,4)               NOT NULL,
    workload_weight      NUMBER(5,4)               NOT NULL,
    -- Priority weights of the SLA compliance component (SLA_ARCHITECTURE.md §9).
    p1_weight            NUMBER(10)                NOT NULL,
    p2_weight            NUMBER(10)                NOT NULL,
    p3_weight            NUMBER(10)                NOT NULL,
    p4_weight            NUMBER(10)                NOT NULL,
    p5_weight            NUMBER(10)                NOT NULL,
    effective_from       TIMESTAMP WITH TIME ZONE  NOT NULL,
    is_active            NUMBER(1)                 NOT NULL,
    created_at           TIMESTAMP WITH TIME ZONE  NOT NULL,
    created_by           VARCHAR2(100 CHAR)        NOT NULL,
    CONSTRAINT pk_performance_score_config PRIMARY KEY (id),
    CONSTRAINT uk_score_config_version UNIQUE (config_version),
    CONSTRAINT ck_score_config_version CHECK (config_version >= 1),
    CONSTRAINT ck_score_config_range CHECK (
        sla_weight BETWEEN 0 AND 1 AND resolution_weight BETWEEN 0 AND 1
        AND quality_weight BETWEEN 0 AND 1 AND effectiveness_weight BETWEEN 0 AND 1
        AND workload_weight BETWEEN 0 AND 1),
    -- Weights must sum to 1.0 (ADR-016); NUMBER(5,4) keeps the sum exact.
    CONSTRAINT ck_score_config_sum CHECK (
        sla_weight + resolution_weight + quality_weight + effectiveness_weight + workload_weight = 1),
    CONSTRAINT ck_score_config_priority CHECK (
        p1_weight >= 0 AND p2_weight >= 0 AND p3_weight >= 0 AND p4_weight >= 0 AND p5_weight >= 0),
    CONSTRAINT ck_score_config_active CHECK (is_active IN (0, 1))
);

-- At most one active weights version (function-based twin of the PostgreSQL partial index).
CREATE UNIQUE INDEX uk_score_config_active ON performance_score_config (
    CASE WHEN is_active = 1 THEN 1 END);

-- Weekly/monthly results; never rewritten (ADR-016). analyst_id NULL = all analysts.
CREATE TABLE performance_snapshots (
    id                   RAW(16)                   NOT NULL,
    analyst_id           RAW(16),
    score_config_id      RAW(16)                   NOT NULL,
    period_type          VARCHAR2(30 CHAR)         NOT NULL,
    period_start         DATE                      NOT NULL,
    period_end           DATE                      NOT NULL,
    resolved_count       NUMBER(10)                NOT NULL,
    reopened_count       NUMBER(10)                NOT NULL,
    breached_count       NUMBER(10)                NOT NULL,
    sla_compliance_pct   NUMBER(5,2),
    first_time_fix_pct   NUMBER(5,2),
    reopen_rate_pct      NUMBER(5,2),
    avg_resolution_seconds    NUMBER(19),
    median_resolution_seconds NUMBER(19),
    sla_component        NUMBER(5,2)               NOT NULL,
    resolution_component NUMBER(5,2)               NOT NULL,
    quality_component    NUMBER(5,2)               NOT NULL,
    effectiveness_component   NUMBER(5,2)          NOT NULL,
    workload_component   NUMBER(5,2)               NOT NULL,
    overall_score        NUMBER(5,2)               NOT NULL,
    computed_at          TIMESTAMP WITH TIME ZONE  NOT NULL,
    created_at           TIMESTAMP WITH TIME ZONE  NOT NULL,
    created_by           VARCHAR2(100 CHAR)        NOT NULL,
    CONSTRAINT pk_performance_snapshots PRIMARY KEY (id),
    CONSTRAINT fk_perf_snap_analyst_id FOREIGN KEY (analyst_id) REFERENCES analysts (id),
    CONSTRAINT fk_perf_snap_score_config FOREIGN KEY (score_config_id)
        REFERENCES performance_score_config (id),
    CONSTRAINT ck_perf_snap_period_type CHECK (period_type IN ('WEEK', 'MONTH')),
    CONSTRAINT ck_perf_snap_period CHECK (period_end > period_start),
    CONSTRAINT ck_perf_snap_counts CHECK (
        resolved_count >= 0 AND reopened_count >= 0 AND breached_count >= 0),
    CONSTRAINT ck_perf_snap_seconds CHECK (
        avg_resolution_seconds >= 0 AND median_resolution_seconds >= 0),
    -- Percentages and normalized components are 0-100 (SLA_ARCHITECTURE.md §9).
    CONSTRAINT ck_perf_snap_pct CHECK (
        sla_compliance_pct BETWEEN 0 AND 100 AND first_time_fix_pct BETWEEN 0 AND 100
        AND reopen_rate_pct BETWEEN 0 AND 100),
    CONSTRAINT ck_perf_snap_components CHECK (
        sla_component BETWEEN 0 AND 100 AND resolution_component BETWEEN 0 AND 100
        AND quality_component BETWEEN 0 AND 100 AND effectiveness_component BETWEEN 0 AND 100
        AND workload_component BETWEEN 0 AND 100 AND overall_score BETWEEN 0 AND 100)
);

-- DATABASE_ARCHITECTURE.md §6; also indexes the analyst foreign key.
CREATE INDEX ix_perf_snap_analyst_period ON performance_snapshots (analyst_id, period_start);
CREATE INDEX ix_perf_snap_score_config ON performance_snapshots (score_config_id);
-- One snapshot per analyst (or "all analysts"), period type and start.
CREATE UNIQUE INDEX uk_perf_snap_period ON performance_snapshots (
    NVL(analyst_id, HEXTORAW('00000000000000000000000000000000')), period_type, period_start);

-- Import: upload -> preview (validated rows) -> explicit confirmation (ADR-012).
CREATE TABLE import_jobs (
    id                   RAW(16)                   NOT NULL,
    app_user_id          RAW(16)                   NOT NULL,
    file_name            VARCHAR2(255 CHAR)        NOT NULL,
    file_type            VARCHAR2(30 CHAR)         NOT NULL,
    file_size_bytes      NUMBER(19)                NOT NULL,
    sha256_checksum      VARCHAR2(64 CHAR)         NOT NULL,
    job_status           VARCHAR2(30 CHAR)         NOT NULL,
    -- How rows whose EasyVista reference already exists are handled; chosen at confirmation.
    duplicate_strategy   VARCHAR2(30 CHAR),
    total_rows           NUMBER(10)                NOT NULL,
    valid_rows           NUMBER(10)                NOT NULL,
    error_rows           NUMBER(10)                NOT NULL,
    imported_rows        NUMBER(10)                NOT NULL,
    skipped_rows         NUMBER(10)                NOT NULL,
    confirmed_at         TIMESTAMP WITH TIME ZONE,
    completed_at         TIMESTAMP WITH TIME ZONE,
    created_at           TIMESTAMP WITH TIME ZONE  NOT NULL,
    created_by           VARCHAR2(100 CHAR)        NOT NULL,
    updated_at           TIMESTAMP WITH TIME ZONE  NOT NULL,
    updated_by           VARCHAR2(100 CHAR)        NOT NULL,
    version              NUMBER(19)                NOT NULL,
    CONSTRAINT pk_import_jobs PRIMARY KEY (id),
    CONSTRAINT fk_import_jobs_app_user_id FOREIGN KEY (app_user_id) REFERENCES app_users (id),
    CONSTRAINT ck_import_jobs_file_type CHECK (file_type IN ('CSV', 'XLSX')),
    CONSTRAINT ck_import_jobs_size CHECK (file_size_bytes > 0),
    CONSTRAINT ck_import_jobs_sha256 CHECK (LENGTH(sha256_checksum) = 64),
    CONSTRAINT ck_import_jobs_status CHECK (job_status IN
        ('PREVIEWED', 'CONFIRMED', 'IMPORTING', 'COMPLETED', 'FAILED', 'CANCELLED')),
    CONSTRAINT ck_import_jobs_duplicates CHECK (duplicate_strategy IN ('SKIP', 'UPDATE')),
    CONSTRAINT ck_import_jobs_confirmed CHECK (
        job_status IN ('PREVIEWED', 'CANCELLED')
        OR (confirmed_at IS NOT NULL AND duplicate_strategy IS NOT NULL)),
    CONSTRAINT ck_import_jobs_counts CHECK (
        total_rows >= 0 AND valid_rows >= 0 AND error_rows >= 0 AND imported_rows >= 0
        AND skipped_rows >= 0 AND valid_rows + error_rows <= total_rows
        AND imported_rows + skipped_rows <= total_rows),
    CONSTRAINT ck_import_jobs_version CHECK (version >= 0)
);

CREATE INDEX ix_import_jobs_app_user_id ON import_jobs (app_user_id);

CREATE TABLE import_job_rows (
    id                   RAW(16)                   NOT NULL,
    import_job_id        RAW(16)                   NOT NULL,
    line_number          NUMBER(10)                NOT NULL,
    easyvista_reference  VARCHAR2(50 CHAR),
    row_status           VARCHAR2(30 CHAR)         NOT NULL,
    error_messages       VARCHAR2(2000 CHAR),
    raw_values           CLOB,
    ticket_id            RAW(16),
    created_at           TIMESTAMP WITH TIME ZONE  NOT NULL,
    created_by           VARCHAR2(100 CHAR)        NOT NULL,
    updated_at           TIMESTAMP WITH TIME ZONE  NOT NULL,
    updated_by           VARCHAR2(100 CHAR)        NOT NULL,
    CONSTRAINT pk_import_job_rows PRIMARY KEY (id),
    -- Leads with import_job_id, so it also indexes the foreign key column.
    CONSTRAINT uk_import_rows_job_line UNIQUE (import_job_id, line_number),
    CONSTRAINT fk_import_rows_job_id FOREIGN KEY (import_job_id) REFERENCES import_jobs (id),
    CONSTRAINT fk_import_rows_ticket_id FOREIGN KEY (ticket_id) REFERENCES tickets (id),
    CONSTRAINT ck_import_rows_line CHECK (line_number >= 1),
    CONSTRAINT ck_import_rows_status CHECK (row_status IN
        ('VALID', 'INVALID', 'IMPORTED', 'SKIPPED', 'FAILED')),
    CONSTRAINT ck_import_rows_errors CHECK (
        row_status NOT IN ('INVALID', 'FAILED') OR error_messages IS NOT NULL)
);

CREATE INDEX ix_import_rows_ticket_id ON import_job_rows (ticket_id);

-- Append-only audit trail: no updated_* columns and no foreign keys, so entries survive the
-- deletion of anything they mention (DATABASE_ARCHITECTURE.md §3, §9). Never store secrets.
CREATE TABLE audit_logs (
    id                   RAW(16)                   NOT NULL,
    occurred_at          TIMESTAMP WITH TIME ZONE  NOT NULL,
    actor_id             RAW(16),
    actor_name           VARCHAR2(100 CHAR),
    action               VARCHAR2(60 CHAR)         NOT NULL,
    outcome              VARCHAR2(30 CHAR)         NOT NULL,
    entity_type          VARCHAR2(60 CHAR),
    entity_id            RAW(16),
    ip_address           VARCHAR2(45 CHAR),
    summary              VARCHAR2(1000 CHAR),
    created_at           TIMESTAMP WITH TIME ZONE  NOT NULL,
    created_by           VARCHAR2(100 CHAR)        NOT NULL,
    CONSTRAINT pk_audit_logs PRIMARY KEY (id),
    CONSTRAINT ck_audit_logs_outcome CHECK (outcome IN ('SUCCESS', 'FAILURE'))
);

CREATE INDEX ix_audit_logs_occurred_at ON audit_logs (occurred_at);
CREATE INDEX ix_audit_logs_actor_at ON audit_logs (actor_id, occurred_at);
CREATE INDEX ix_audit_logs_entity ON audit_logs (entity_type, entity_id);
