-- V4 resolution and investigation modules: resolution cycles, immutable resolutions,
-- investigations, investigation sessions and time per Kanban stage (PostgreSQL).
-- Paired with db/migration/oracle/V4__create_investigation_resolution_tables.sql.
-- History is never deleted: no foreign key cascades deletes (DATABASE_ARCHITECTURE.md §4).

-- One row per resolution cycle: cycle 1 opens at registration, each reopening opens the next.
CREATE TABLE ticket_resolution_cycles (
    id                   uuid          NOT NULL,
    ticket_id            uuid          NOT NULL,
    cycle_number         integer       NOT NULL,
    opened_at            timestamptz   NOT NULL,
    closed_at            timestamptz,
    reopen_reason        varchar(1000),
    created_at           timestamptz   NOT NULL,
    created_by           varchar(100)  NOT NULL,
    updated_at           timestamptz   NOT NULL,
    updated_by           varchar(100)  NOT NULL,
    version              bigint        NOT NULL,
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

-- At most one open cycle per ticket (sla-engine / postgresql skills).
CREATE UNIQUE INDEX ux_cycles_open ON ticket_resolution_cycles (ticket_id) WHERE closed_at IS NULL;

-- Never updated: a correction is a new row whose supersedes_id points to the corrected one.
CREATE TABLE ticket_resolutions (
    id                   uuid          NOT NULL,
    cycle_id             uuid          NOT NULL,
    ticket_id            uuid          NOT NULL,
    analyst_id           uuid,
    supersedes_id        uuid,
    resolved_at          timestamptz   NOT NULL,
    resolved_by          varchar(100)  NOT NULL,
    summary              varchar(2000) NOT NULL,
    root_cause           text,
    solution             text,
    calendar_seconds     bigint        NOT NULL,
    business_seconds     bigint,
    sla_outcome          varchar(30)   NOT NULL,
    created_at           timestamptz   NOT NULL,
    created_by           varchar(100)  NOT NULL,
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
    id                   uuid          NOT NULL,
    ticket_id            uuid          NOT NULL,
    cycle_id             uuid          NOT NULL,
    analyst_id           uuid,
    title                varchar(255)  NOT NULL,
    investigation_status varchar(30)   NOT NULL,
    symptoms             text,
    notes                text,
    findings             text,
    root_cause           text,
    actions_taken        text,
    started_at           timestamptz,
    completed_at         timestamptz,
    created_at           timestamptz   NOT NULL,
    created_by           varchar(100)  NOT NULL,
    updated_at           timestamptz   NOT NULL,
    updated_by           varchar(100)  NOT NULL,
    version              bigint        NOT NULL,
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
    id                   uuid          NOT NULL,
    investigation_id     uuid          NOT NULL,
    app_user_id          uuid          NOT NULL,
    started_at           timestamptz   NOT NULL,
    stopped_at           timestamptz,
    end_kind             varchar(30),
    created_at           timestamptz   NOT NULL,
    created_by           varchar(100)  NOT NULL,
    updated_at           timestamptz   NOT NULL,
    updated_by           varchar(100)  NOT NULL,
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
CREATE UNIQUE INDEX uk_inv_sessions_one_running ON ticket_investigation_sessions (app_user_id)
    WHERE stopped_at IS NULL;

-- Time spent in each Kanban stage: one interval per status entry.
CREATE TABLE ticket_time_entries (
    id                   uuid          NOT NULL,
    ticket_id            uuid          NOT NULL,
    cycle_id             uuid,
    status               varchar(30)   NOT NULL,
    entered_at           timestamptz   NOT NULL,
    exited_at            timestamptz,
    duration_seconds     bigint,
    created_at           timestamptz   NOT NULL,
    created_by           varchar(100)  NOT NULL,
    updated_at           timestamptz   NOT NULL,
    updated_by           varchar(100)  NOT NULL,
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
CREATE UNIQUE INDEX uk_time_entries_one_open ON ticket_time_entries (ticket_id) WHERE exited_at IS NULL;
