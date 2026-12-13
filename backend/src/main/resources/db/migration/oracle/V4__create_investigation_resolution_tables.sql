-- V4 resolution and investigation modules: resolution cycles, immutable resolutions,
-- investigations, investigation sessions and time per Kanban stage (Oracle 19c+ / 23ai).
-- Paired with db/migration/postgresql/V4__create_investigation_resolution_tables.sql.
-- History is never deleted: no foreign key cascades deletes (DATABASE_ARCHITECTURE.md §4).

-- One row per resolution cycle: cycle 1 opens at registration, each reopening opens the next.
CREATE TABLE ticket_resolution_cycles (
    id                   RAW(16)                   NOT NULL,
    ticket_id            RAW(16)                   NOT NULL,
    cycle_number         NUMBER(10)                NOT NULL,
    opened_at            TIMESTAMP WITH TIME ZONE  NOT NULL,
    closed_at            TIMESTAMP WITH TIME ZONE,
    reopen_reason        VARCHAR2(1000 CHAR),
    created_at           TIMESTAMP WITH TIME ZONE  NOT NULL,
    created_by           VARCHAR2(100 CHAR)        NOT NULL,
    updated_at           TIMESTAMP WITH TIME ZONE  NOT NULL,
    updated_by           VARCHAR2(100 CHAR)        NOT NULL,
    version              NUMBER(19)                NOT NULL,
    CONSTRAINT pk_ticket_resolution_cycles PRIMARY KEY (id),
    -- Leads with ticket_id, so it also indexes the foreign key column.
    CONSTRAINT uk_res_cycles_ticket_number UNIQUE (ticket_id, cycle_number),
    CONSTRAINT fk_res_cycles_ticket_id FOREIGN KEY (ticket_id) REFERENCES tickets (id),
    CONSTRAINT ck_res_cycles_number CHECK (cycle_number >= 1),
    CONSTRAINT ck_res_cycles_closed CHECK (closed_at IS NULL OR closed_at >= opened_at),
    -- Reopening requires a reason (APPLICATION_ARCHITECTURE.md §3); the first cycle has none.
    CONSTRAINT ck_res_cycles_reopen_reason CHECK (
        (cycle_number = 1 AND reopen_reason IS NULL)
        OR (cycle_number > 1 AND reopen_reason IS NOT NULL)),
    CONSTRAINT ck_res_cycles_version CHECK (version >= 0)
);

-- At most one open cycle per ticket. Function-based twin of the PostgreSQL partial index:
-- closed cycles map to NULL and are not indexed (sla-engine / oracle skills).
CREATE UNIQUE INDEX ux_cycles_open ON ticket_resolution_cycles (
    CASE WHEN closed_at IS NULL THEN ticket_id END);

-- Never updated: a correction is a new row whose supersedes_id points to the corrected one.
CREATE TABLE ticket_resolutions (
    id                   RAW(16)                   NOT NULL,
    cycle_id             RAW(16)                   NOT NULL,
    ticket_id            RAW(16)                   NOT NULL,
    analyst_id           RAW(16),
    supersedes_id        RAW(16),
    resolved_at          TIMESTAMP WITH TIME ZONE  NOT NULL,
    resolved_by          VARCHAR2(100 CHAR)        NOT NULL,
    summary              VARCHAR2(2000 CHAR)       NOT NULL,
    root_cause           CLOB,
    solution             CLOB,
    calendar_seconds     NUMBER(19)                NOT NULL,
    business_seconds     NUMBER(19),
    sla_outcome          VARCHAR2(30 CHAR)         NOT NULL,
    created_at           TIMESTAMP WITH TIME ZONE  NOT NULL,
    created_by           VARCHAR2(100 CHAR)        NOT NULL,
    CONSTRAINT pk_ticket_resolutions PRIMARY KEY (id),
    -- A resolution is superseded at most once; also indexes the self foreign key.
    CONSTRAINT uk_resolutions_supersedes UNIQUE (supersedes_id),
    CONSTRAINT fk_resolutions_cycle_id FOREIGN KEY (cycle_id) REFERENCES ticket_resolution_cycles (id),
    CONSTRAINT fk_resolutions_ticket_id FOREIGN KEY (ticket_id) REFERENCES tickets (id),
    CONSTRAINT fk_resolutions_analyst_id FOREIGN KEY (analyst_id) REFERENCES analysts (id),
    CONSTRAINT fk_resolutions_supersedes_id FOREIGN KEY (supersedes_id) REFERENCES ticket_resolutions (id),
    CONSTRAINT ck_resolutions_not_self CHECK (supersedes_id IS NULL OR supersedes_id <> id),
    CONSTRAINT ck_resolutions_calendar_secs CHECK (calendar_seconds >= 0),
    CONSTRAINT ck_resolutions_business_secs CHECK (business_seconds >= 0),
    CONSTRAINT ck_resolutions_outcome CHECK (sla_outcome IN
        ('RESOLVED_WITHIN_SLA', 'RESOLVED_OUTSIDE_SLA', 'NOT_CONFIGURED'))
);

CREATE INDEX ix_resolutions_cycle_id ON ticket_resolutions (cycle_id);
CREATE INDEX ix_resolutions_ticket_id ON ticket_resolutions (ticket_id);
CREATE INDEX ix_resolutions_analyst_id ON ticket_resolutions (analyst_id);
CREATE INDEX ix_resolutions_resolved_at ON ticket_resolutions (resolved_at);

CREATE TABLE ticket_investigations (
    id                   RAW(16)                   NOT NULL,
    ticket_id            RAW(16)                   NOT NULL,
    cycle_id             RAW(16)                   NOT NULL,
    analyst_id           RAW(16),
    title                VARCHAR2(255 CHAR)        NOT NULL,
    investigation_status VARCHAR2(30 CHAR)         NOT NULL,
    symptoms             CLOB,
    notes                CLOB,
    findings             CLOB,
    root_cause           CLOB,
    actions_taken        CLOB,
    started_at           TIMESTAMP WITH TIME ZONE,
    completed_at         TIMESTAMP WITH TIME ZONE,
    created_at           TIMESTAMP WITH TIME ZONE  NOT NULL,
    created_by           VARCHAR2(100 CHAR)        NOT NULL,
    updated_at           TIMESTAMP WITH TIME ZONE  NOT NULL,
    updated_by           VARCHAR2(100 CHAR)        NOT NULL,
    version              NUMBER(19)                NOT NULL,
    CONSTRAINT pk_ticket_investigations PRIMARY KEY (id),
    CONSTRAINT fk_investigations_ticket_id FOREIGN KEY (ticket_id) REFERENCES tickets (id),
    CONSTRAINT fk_investigations_cycle_id FOREIGN KEY (cycle_id) REFERENCES ticket_resolution_cycles (id),
    CONSTRAINT fk_investigations_analyst_id FOREIGN KEY (analyst_id) REFERENCES analysts (id),
    CONSTRAINT ck_investigations_status CHECK (investigation_status IN ('OPEN', 'COMPLETED')),
    CONSTRAINT ck_investigations_completed CHECK (
        completed_at IS NULL OR (started_at IS NOT NULL AND completed_at >= started_at)),
    CONSTRAINT ck_investigations_version CHECK (version >= 0)
);

CREATE INDEX ix_investigations_ticket_id ON ticket_investigations (ticket_id);
CREATE INDEX ix_investigations_cycle_id ON ticket_investigations (cycle_id);
CREATE INDEX ix_investigations_analyst_id ON ticket_investigations (analyst_id);

-- One row per working interval. Pause and stop both end the interval (end_kind);
-- resuming opens a new row. Active working time = sum of closed intervals.
CREATE TABLE ticket_investigation_sessions (
    id                   RAW(16)                   NOT NULL,
    investigation_id     RAW(16)                   NOT NULL,
    app_user_id          RAW(16)                   NOT NULL,
    started_at           TIMESTAMP WITH TIME ZONE  NOT NULL,
    stopped_at           TIMESTAMP WITH TIME ZONE,
    end_kind             VARCHAR2(30 CHAR),
    created_at           TIMESTAMP WITH TIME ZONE  NOT NULL,
    created_by           VARCHAR2(100 CHAR)        NOT NULL,
    updated_at           TIMESTAMP WITH TIME ZONE  NOT NULL,
    updated_by           VARCHAR2(100 CHAR)        NOT NULL,
    CONSTRAINT pk_inv_sessions PRIMARY KEY (id),
    CONSTRAINT fk_inv_sessions_investigation FOREIGN KEY (investigation_id)
        REFERENCES ticket_investigations (id),
    CONSTRAINT fk_inv_sessions_app_user_id FOREIGN KEY (app_user_id) REFERENCES app_users (id),
    CONSTRAINT ck_inv_sessions_stopped CHECK (stopped_at IS NULL OR stopped_at >= started_at),
    CONSTRAINT ck_inv_sessions_end_kind CHECK (
        (stopped_at IS NULL AND end_kind IS NULL)
        -- end_kind IS NOT NULL is required: a NULL inside IN makes the check pass silently.
        OR (stopped_at IS NOT NULL AND end_kind IS NOT NULL AND end_kind IN ('PAUSED', 'STOPPED')))
);

CREATE INDEX ix_inv_sessions_investigation ON ticket_investigation_sessions (investigation_id);
CREATE INDEX ix_inv_sessions_app_user_id ON ticket_investigation_sessions (app_user_id);
-- A user has at most one running session (TASK-031 rule, enforced by the database too).
CREATE UNIQUE INDEX uk_inv_sessions_one_running ON ticket_investigation_sessions (
    CASE WHEN stopped_at IS NULL THEN app_user_id END);

-- Time spent in each Kanban stage: one interval per status entry.
CREATE TABLE ticket_time_entries (
    id                   RAW(16)                   NOT NULL,
    ticket_id            RAW(16)                   NOT NULL,
    cycle_id             RAW(16),
    status               VARCHAR2(30 CHAR)         NOT NULL,
    entered_at           TIMESTAMP WITH TIME ZONE  NOT NULL,
    exited_at            TIMESTAMP WITH TIME ZONE,
    duration_seconds     NUMBER(19),
    created_at           TIMESTAMP WITH TIME ZONE  NOT NULL,
    created_by           VARCHAR2(100 CHAR)        NOT NULL,
    updated_at           TIMESTAMP WITH TIME ZONE  NOT NULL,
    updated_by           VARCHAR2(100 CHAR)        NOT NULL,
    CONSTRAINT pk_ticket_time_entries PRIMARY KEY (id),
    CONSTRAINT fk_time_entries_ticket_id FOREIGN KEY (ticket_id) REFERENCES tickets (id),
    CONSTRAINT fk_time_entries_cycle_id FOREIGN KEY (cycle_id) REFERENCES ticket_resolution_cycles (id),
    CONSTRAINT ck_time_entries_status CHECK (status IN
        ('NEW', 'TO_DO', 'IN_PROGRESS', 'WAITING', 'RESOLVED', 'REOPENED', 'ARCHIVED')),
    CONSTRAINT ck_time_entries_exited CHECK (exited_at IS NULL OR exited_at >= entered_at),
    CONSTRAINT ck_time_entries_duration CHECK (
        (exited_at IS NULL AND duration_seconds IS NULL)
        -- duration_seconds IS NOT NULL is required: NULL >= 0 makes the check pass silently.
        OR (exited_at IS NOT NULL AND duration_seconds IS NOT NULL AND duration_seconds >= 0))
);

CREATE INDEX ix_time_entries_ticket_at ON ticket_time_entries (ticket_id, entered_at);
CREATE INDEX ix_time_entries_cycle_id ON ticket_time_entries (cycle_id);
-- A ticket is in exactly one stage at a time: at most one open entry.
CREATE UNIQUE INDEX uk_time_entries_one_open ON ticket_time_entries (
    CASE WHEN exited_at IS NULL THEN ticket_id END);
