-- V5 SLA module: business calendars, versioned policies and per-cycle tracking (Oracle 19c+ / 23ai).
-- Paired with db/migration/postgresql/V5__create_sla_tables.sql (same structure and names).
-- No seed rows: every SLA target and calendar is configured by the owner (SLA_ARCHITECTURE.md;
-- without an active policy a ticket's SLA state is NOT_CONFIGURED).

CREATE TABLE sla_calendars (
    id                   RAW(16)                   NOT NULL,
    name                 VARCHAR2(100 CHAR)        NOT NULL,
    zone_id              VARCHAR2(64 CHAR)         NOT NULL,
    is_default           NUMBER(1)                 NOT NULL,
    created_at           TIMESTAMP WITH TIME ZONE  NOT NULL,
    created_by           VARCHAR2(100 CHAR)        NOT NULL,
    updated_at           TIMESTAMP WITH TIME ZONE  NOT NULL,
    updated_by           VARCHAR2(100 CHAR)        NOT NULL,
    version              NUMBER(19)                NOT NULL,
    CONSTRAINT pk_sla_calendars PRIMARY KEY (id),
    CONSTRAINT ck_sla_calendars_default CHECK (is_default IN (0, 1)),
    CONSTRAINT ck_sla_calendars_version CHECK (version >= 0)
);

CREATE UNIQUE INDEX uk_sla_calendars_name ON sla_calendars (LOWER(name));
-- At most one default calendar (function-based twin of the PostgreSQL partial index).
CREATE UNIQUE INDEX uk_sla_calendars_default ON sla_calendars (CASE WHEN is_default = 1 THEN 1 END);

-- Working intervals as seconds from midnight in the calendar zone (portable: Oracle has no TIME
-- type). Several intervals per day are allowed; non-overlap is a cross-row rule checked by the
-- SLA module (TASK-028).
CREATE TABLE sla_calendar_working_hours (
    id                   RAW(16)                   NOT NULL,
    calendar_id          RAW(16)                   NOT NULL,
    day_of_week          NUMBER(10)                NOT NULL,
    start_seconds        NUMBER(10)                NOT NULL,
    end_seconds          NUMBER(10)                NOT NULL,
    created_at           TIMESTAMP WITH TIME ZONE  NOT NULL,
    created_by           VARCHAR2(100 CHAR)        NOT NULL,
    updated_at           TIMESTAMP WITH TIME ZONE  NOT NULL,
    updated_by           VARCHAR2(100 CHAR)        NOT NULL,
    CONSTRAINT pk_sla_working_hours PRIMARY KEY (id),
    -- Leads with calendar_id, so it also indexes the foreign key column.
    CONSTRAINT uk_sla_working_hours_start UNIQUE (calendar_id, day_of_week, start_seconds),
    CONSTRAINT fk_sla_working_hours_calendar FOREIGN KEY (calendar_id) REFERENCES sla_calendars (id),
    -- ISO-8601 day of week: 1 = Monday ... 7 = Sunday (java.time.DayOfWeek).
    CONSTRAINT ck_sla_working_hours_day CHECK (day_of_week BETWEEN 1 AND 7),
    CONSTRAINT ck_sla_working_hours_range CHECK (
        start_seconds >= 0 AND end_seconds <= 86400 AND start_seconds < end_seconds)
);

CREATE TABLE sla_calendar_holidays (
    id                   RAW(16)                   NOT NULL,
    calendar_id          RAW(16)                   NOT NULL,
    holiday_on           DATE                      NOT NULL,
    description          VARCHAR2(200 CHAR),
    is_recurring_yearly  NUMBER(1)                 NOT NULL,
    created_at           TIMESTAMP WITH TIME ZONE  NOT NULL,
    created_by           VARCHAR2(100 CHAR)        NOT NULL,
    updated_at           TIMESTAMP WITH TIME ZONE  NOT NULL,
    updated_by           VARCHAR2(100 CHAR)        NOT NULL,
    CONSTRAINT pk_sla_calendar_holidays PRIMARY KEY (id),
    CONSTRAINT uk_sla_holidays_calendar_date UNIQUE (calendar_id, holiday_on),
    CONSTRAINT fk_sla_holidays_calendar_id FOREIGN KEY (calendar_id) REFERENCES sla_calendars (id),
    CONSTRAINT ck_sla_holidays_recurring CHECK (is_recurring_yearly IN (0, 1))
);

-- Versioned: a policy used by a tracking row is never edited; a change is a new row.
CREATE TABLE sla_policies (
    id                   RAW(16)                   NOT NULL,
    priority_id          RAW(16)                   NOT NULL,
    calendar_id          RAW(16),
    timing_mode          VARCHAR2(30 CHAR)         NOT NULL,
    target_response_seconds   NUMBER(19),
    target_resolution_seconds NUMBER(19)           NOT NULL,
    waiting_pauses_clock NUMBER(1)                 NOT NULL,
    warning_pct          NUMBER(10)                NOT NULL,
    critical_pct         NUMBER(10)                NOT NULL,
    -- Ordered escalation % list, e.g. '50,75,100' (no array columns, DATABASE_ARCHITECTURE.md §1).
    escalation_thresholds VARCHAR2(100 CHAR),
    effective_from       TIMESTAMP WITH TIME ZONE  NOT NULL,
    is_active            NUMBER(1)                 NOT NULL,
    created_at           TIMESTAMP WITH TIME ZONE  NOT NULL,
    created_by           VARCHAR2(100 CHAR)        NOT NULL,
    updated_at           TIMESTAMP WITH TIME ZONE  NOT NULL,
    updated_by           VARCHAR2(100 CHAR)        NOT NULL,
    version              NUMBER(19)                NOT NULL,
    CONSTRAINT pk_sla_policies PRIMARY KEY (id),
    CONSTRAINT fk_sla_policies_priority_id FOREIGN KEY (priority_id) REFERENCES ticket_priorities (id),
    CONSTRAINT fk_sla_policies_calendar_id FOREIGN KEY (calendar_id) REFERENCES sla_calendars (id),
    CONSTRAINT ck_sla_policies_timing_mode CHECK (timing_mode IN ('CALENDAR', 'BUSINESS')),
    CONSTRAINT ck_sla_policies_calendar CHECK (timing_mode = 'CALENDAR' OR calendar_id IS NOT NULL),
    CONSTRAINT ck_sla_policies_response CHECK (target_response_seconds > 0),
    CONSTRAINT ck_sla_policies_resolution CHECK (target_resolution_seconds > 0),
    -- SLA_ARCHITECTURE.md §2 / DATABASE_ARCHITECTURE.md §4: 0 < warning < critical <= 100.
    CONSTRAINT ck_sla_policies_pct CHECK (
        warning_pct > 0 AND warning_pct < critical_pct AND critical_pct <= 100),
    CONSTRAINT ck_sla_policies_escalation CHECK (
        REGEXP_LIKE(escalation_thresholds, '^[0-9]{1,3}(,[0-9]{1,3})*$')),
    CONSTRAINT ck_sla_policies_waiting CHECK (waiting_pauses_clock IN (0, 1)),
    CONSTRAINT ck_sla_policies_active CHECK (is_active IN (0, 1)),
    CONSTRAINT ck_sla_policies_version CHECK (version >= 0)
);

CREATE INDEX ix_sla_policies_priority_id ON sla_policies (priority_id);
CREATE INDEX ix_sla_policies_calendar_id ON sla_policies (calendar_id);
-- One active policy per (priority, calendar); "no calendar" counts as one calendar.
-- Function-based twin of the PostgreSQL partial index: inactive rows are not indexed.
CREATE UNIQUE INDEX uk_sla_policies_active ON sla_policies (
    CASE WHEN is_active = 1 THEN priority_id END,
    CASE WHEN is_active = 1 THEN NVL(calendar_id, HEXTORAW('00000000000000000000000000000000')) END);

-- One tracking row per resolution cycle; policy_id is the version used (NULL = not configured).
CREATE TABLE sla_tracking (
    id                   RAW(16)                   NOT NULL,
    cycle_id             RAW(16)                   NOT NULL,
    ticket_id            RAW(16)                   NOT NULL,
    policy_id            RAW(16),
    cycle_started_at     TIMESTAMP WITH TIME ZONE  NOT NULL,
    first_response_at    TIMESTAMP WITH TIME ZONE,
    investigation_started_at TIMESTAMP WITH TIME ZONE,
    resolved_at          TIMESTAMP WITH TIME ZONE,
    deadline_at          TIMESTAMP WITH TIME ZONE,
    response_deadline_at TIMESTAMP WITH TIME ZONE,
    consumed_seconds     NUMBER(19)                NOT NULL,
    waiting_seconds      NUMBER(19)                NOT NULL,
    paused_since         TIMESTAMP WITH TIME ZONE,
    breached_at          TIMESTAMP WITH TIME ZONE,
    sla_state            VARCHAR2(30 CHAR)         NOT NULL,
    last_evaluated_at    TIMESTAMP WITH TIME ZONE,
    created_at           TIMESTAMP WITH TIME ZONE  NOT NULL,
    created_by           VARCHAR2(100 CHAR)        NOT NULL,
    updated_at           TIMESTAMP WITH TIME ZONE  NOT NULL,
    updated_by           VARCHAR2(100 CHAR)        NOT NULL,
    version              NUMBER(19)                NOT NULL,
    CONSTRAINT pk_sla_tracking PRIMARY KEY (id),
    -- 1-1 with the cycle; also indexes the foreign key column.
    CONSTRAINT uk_sla_tracking_cycle_id UNIQUE (cycle_id),
    CONSTRAINT fk_sla_tracking_cycle_id FOREIGN KEY (cycle_id) REFERENCES ticket_resolution_cycles (id),
    CONSTRAINT fk_sla_tracking_ticket_id FOREIGN KEY (ticket_id) REFERENCES tickets (id),
    CONSTRAINT fk_sla_tracking_policy_id FOREIGN KEY (policy_id) REFERENCES sla_policies (id),
    CONSTRAINT ck_sla_tracking_state CHECK (sla_state IN ('NOT_CONFIGURED', 'WITHIN_SLA', 'APPROACHING',
        'CRITICAL', 'BREACHED', 'RESOLVED_WITHIN_SLA', 'RESOLVED_OUTSIDE_SLA')),
    CONSTRAINT ck_sla_tracking_policy CHECK (
        (policy_id IS NULL AND sla_state = 'NOT_CONFIGURED')
        OR (policy_id IS NOT NULL AND sla_state <> 'NOT_CONFIGURED')),
    CONSTRAINT ck_sla_tracking_resolved CHECK (
        sla_state NOT IN ('RESOLVED_WITHIN_SLA', 'RESOLVED_OUTSIDE_SLA') OR resolved_at IS NOT NULL),
    CONSTRAINT ck_sla_tracking_consumed CHECK (consumed_seconds >= 0),
    CONSTRAINT ck_sla_tracking_waiting CHECK (waiting_seconds >= 0),
    CONSTRAINT ck_sla_tracking_version CHECK (version >= 0)
);

CREATE INDEX ix_sla_tracking_ticket_id ON sla_tracking (ticket_id);
CREATE INDEX ix_sla_tracking_policy_id ON sla_tracking (policy_id);
CREATE INDEX ix_sla_tracking_state_deadline ON sla_tracking (sla_state, deadline_at);
