-- V6 knowledge, analytics, import/export and audit modules (PostgreSQL).
-- Paired with db/migration/oracle/V6__create_knowledge_analytics_audit_tables.sql.
-- No seed rows: metric definitions and score weights are configured by the owner (ADR-016).

CREATE TABLE knowledge_articles (
    id                   uuid          NOT NULL,
    title                varchar(255)  NOT NULL,
    summary              varchar(1000),
    problem              text,
    root_cause           text,
    solution             text,
    workaround           text,
    category_id          uuid,
    source_ticket_id     uuid,
    article_status       varchar(30)   NOT NULL,
    published_at         timestamptz,
    created_at           timestamptz   NOT NULL,
    created_by           varchar(100)  NOT NULL,
    updated_at           timestamptz   NOT NULL,
    updated_by           varchar(100)  NOT NULL,
    version              bigint        NOT NULL,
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
    article_id           uuid          NOT NULL,
    tag_id               uuid          NOT NULL,
    created_at           timestamptz   NOT NULL,
    created_by           varchar(100)  NOT NULL,
    CONSTRAINT pk_knowledge_article_tags PRIMARY KEY (article_id, tag_id),
    CONSTRAINT fk_ka_tags_article_id FOREIGN KEY (article_id) REFERENCES knowledge_articles (id),
    CONSTRAINT fk_ka_tags_tag_id FOREIGN KEY (tag_id) REFERENCES tags (id)
);

CREATE INDEX ix_ka_tags_tag_id ON knowledge_article_tags (tag_id);

CREATE TABLE knowledge_article_tickets (
    article_id           uuid          NOT NULL,
    ticket_id            uuid          NOT NULL,
    created_at           timestamptz   NOT NULL,
    created_by           varchar(100)  NOT NULL,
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
    id                   uuid          NOT NULL,
    code                 varchar(50)   NOT NULL,
    name                 varchar(150)  NOT NULL,
    description          varchar(1000),
    unit                 varchar(30)   NOT NULL,
    is_higher_better     boolean       NOT NULL,
    is_active            boolean       NOT NULL,
    created_at           timestamptz   NOT NULL,
    created_by           varchar(100)  NOT NULL,
    updated_at           timestamptz   NOT NULL,
    updated_by           varchar(100)  NOT NULL,
    version              bigint        NOT NULL,
    CONSTRAINT pk_performance_metrics PRIMARY KEY (id),
    CONSTRAINT uk_perf_metrics_code UNIQUE (code),
    CONSTRAINT ck_perf_metrics_unit CHECK (unit IN ('PERCENT', 'SECONDS', 'COUNT', 'RATIO', 'SCORE')),
    CONSTRAINT ck_perf_metrics_version CHECK (version >= 0)
);

-- Versioned score weights (ADR-016): a change is a new row, past snapshots keep their version.
CREATE TABLE performance_score_config (
    id                   uuid          NOT NULL,
    config_version       integer       NOT NULL,
    sla_weight           numeric(5,4)  NOT NULL,
    resolution_weight    numeric(5,4)  NOT NULL,
    quality_weight       numeric(5,4)  NOT NULL,
    effectiveness_weight numeric(5,4)  NOT NULL,
    workload_weight      numeric(5,4)  NOT NULL,
    -- Priority weights of the SLA compliance component (SLA_ARCHITECTURE.md §9).
    p1_weight            integer       NOT NULL,
    p2_weight            integer       NOT NULL,
    p3_weight            integer       NOT NULL,
    p4_weight            integer       NOT NULL,
    p5_weight            integer       NOT NULL,
    effective_from       timestamptz   NOT NULL,
    is_active            boolean       NOT NULL,
    created_at           timestamptz   NOT NULL,
    created_by           varchar(100)  NOT NULL,
    CONSTRAINT pk_performance_score_config PRIMARY KEY (id),
    CONSTRAINT uk_score_config_version UNIQUE (config_version),
    CONSTRAINT ck_score_config_version CHECK (config_version >= 1),
    CONSTRAINT ck_score_config_range CHECK (
        sla_weight BETWEEN 0 AND 1 AND resolution_weight BETWEEN 0 AND 1
        AND quality_weight BETWEEN 0 AND 1 AND effectiveness_weight BETWEEN 0 AND 1
        AND workload_weight BETWEEN 0 AND 1),
    -- Weights must sum to 1.0 (ADR-016); numeric(5,4) keeps the sum exact.
    CONSTRAINT ck_score_config_sum CHECK (
        sla_weight + resolution_weight + quality_weight + effectiveness_weight + workload_weight = 1),
    CONSTRAINT ck_score_config_priority CHECK (
        p1_weight >= 0 AND p2_weight >= 0 AND p3_weight >= 0 AND p4_weight >= 0 AND p5_weight >= 0)
);

-- At most one active weights version.
CREATE UNIQUE INDEX uk_score_config_active ON performance_score_config (is_active) WHERE is_active;

-- Weekly/monthly results; never rewritten (ADR-016). analyst_id NULL = all analysts.
CREATE TABLE performance_snapshots (
    id                   uuid          NOT NULL,
    analyst_id           uuid,
    score_config_id      uuid          NOT NULL,
    period_type          varchar(30)   NOT NULL,
    period_start         date          NOT NULL,
    period_end           date          NOT NULL,
    resolved_count       integer       NOT NULL,
    reopened_count       integer       NOT NULL,
    breached_count       integer       NOT NULL,
    sla_compliance_pct   numeric(5,2),
    first_time_fix_pct   numeric(5,2),
    reopen_rate_pct      numeric(5,2),
    avg_resolution_seconds    bigint,
    median_resolution_seconds bigint,
    sla_component        numeric(5,2)  NOT NULL,
    resolution_component numeric(5,2)  NOT NULL,
    quality_component    numeric(5,2)  NOT NULL,
    effectiveness_component   numeric(5,2) NOT NULL,
    workload_component   numeric(5,2)  NOT NULL,
    overall_score        numeric(5,2)  NOT NULL,
    computed_at          timestamptz   NOT NULL,
    created_at           timestamptz   NOT NULL,
    created_by           varchar(100)  NOT NULL,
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
CREATE UNIQUE INDEX uk_perf_snap_period ON performance_snapshots
    ((COALESCE(analyst_id, '00000000-0000-0000-0000-000000000000'::uuid)), period_type, period_start);

-- Import: upload -> preview (validated rows) -> explicit confirmation (ADR-012).
CREATE TABLE import_jobs (
    id                   uuid          NOT NULL,
    app_user_id          uuid          NOT NULL,
    file_name            varchar(255)  NOT NULL,
    file_type            varchar(30)   NOT NULL,
    file_size_bytes      bigint        NOT NULL,
    sha256_checksum      varchar(64)   NOT NULL,
    job_status           varchar(30)   NOT NULL,
    -- How rows whose EasyVista reference already exists are handled; chosen at confirmation.
    duplicate_strategy   varchar(30),
    total_rows           integer       NOT NULL,
    valid_rows           integer       NOT NULL,
    error_rows           integer       NOT NULL,
    imported_rows        integer       NOT NULL,
    skipped_rows         integer       NOT NULL,
    confirmed_at         timestamptz,
    completed_at         timestamptz,
    created_at           timestamptz   NOT NULL,
    created_by           varchar(100)  NOT NULL,
    updated_at           timestamptz   NOT NULL,
    updated_by           varchar(100)  NOT NULL,
    version              bigint        NOT NULL,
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
    id                   uuid          NOT NULL,
    import_job_id        uuid          NOT NULL,
    line_number          integer       NOT NULL,
    easyvista_reference  varchar(50),
    row_status           varchar(30)   NOT NULL,
    error_messages       varchar(2000),
    raw_values           text,
    ticket_id            uuid,
    created_at           timestamptz   NOT NULL,
    created_by           varchar(100)  NOT NULL,
    updated_at           timestamptz   NOT NULL,
    updated_by           varchar(100)  NOT NULL,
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
    id                   uuid          NOT NULL,
    occurred_at          timestamptz   NOT NULL,
    actor_id             uuid,
    actor_name           varchar(100),
    action               varchar(60)   NOT NULL,
    outcome              varchar(30)   NOT NULL,
    entity_type          varchar(60),
    entity_id            uuid,
    ip_address           varchar(45),
    summary              varchar(1000),
    created_at           timestamptz   NOT NULL,
    created_by           varchar(100)  NOT NULL,
    CONSTRAINT pk_audit_logs PRIMARY KEY (id),
    CONSTRAINT ck_audit_logs_outcome CHECK (outcome IN ('SUCCESS', 'FAILURE'))
);

CREATE INDEX ix_audit_logs_occurred_at ON audit_logs (occurred_at);
CREATE INDEX ix_audit_logs_actor_at ON audit_logs (actor_id, occurred_at);
CREATE INDEX ix_audit_logs_entity ON audit_logs (entity_type, entity_id);
