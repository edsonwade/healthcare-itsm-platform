-- V5 SLA module: business calendars, versioned policies and per-cycle tracking (PostgreSQL).
-- Paired with db/migration/oracle/V5__create_sla_tables.sql (same structure and names).
-- No seed rows: every SLA target and calendar is configured by the owner (SLA_ARCHITECTURE.md;
-- without an active policy a ticket's SLA state is NOT_CONFIGURED).

CREATE TABLE sla_calendars (
    id                   uuid          NOT NULL,
    name                 varchar(100)  NOT NULL,
    zone_id              varchar(64)   NOT NULL,
    is_default           boolean       NOT NULL,
    created_at           timestamptz   NOT NULL,
    created_by           varchar(100)  NOT NULL,
    updated_at           timestamptz   NOT NULL,
    updated_by           varchar(100)  NOT NULL,
    version              bigint        NOT NULL,
    CONSTRAINT pk_sla_calendars PRIMARY KEY (id),
    CONSTRAINT ck_sla_calendars_version CHECK (version >= 0)
);

CREATE UNIQUE INDEX uk_sla_calendars_name ON sla_calendars (LOWER(name));
-- At most one default calendar.
CREATE UNIQUE INDEX uk_sla_calendars_default ON sla_calendars (is_default) WHERE is_default;

-- Working intervals as seconds from midnight in the calendar zone (portable: Oracle has no TIME
-- type). Several intervals per day are allowed; non-overlap is a cross-row rule checked by the
-- SLA module (TASK-028).
CREATE TABLE sla_calendar_working_hours (
    id                   uuid          NOT NULL,
    calendar_id          uuid          NOT NULL,
    day_of_week          integer       NOT NULL,
    start_seconds        integer       NOT NULL,
    end_seconds          integer       NOT NULL,
    created_at           timestamptz   NOT NULL,
    created_by           varchar(100)  NOT NULL,
    updated_at           timestamptz   NOT NULL,
    updated_by           varchar(100)  NOT NULL,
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
    id                   uuid          NOT NULL,
    calendar_id          uuid          NOT NULL,
    holiday_on           date          NOT NULL,
    description          varchar(200),
    is_recurring_yearly  boolean       NOT NULL,
    created_at           timestamptz   NOT NULL,
    created_by           varchar(100)  NOT NULL,
    updated_at           timestamptz   NOT NULL,
    updated_by           varchar(100)  NOT NULL,
    CONSTRAINT pk_sla_calendar_holidays PRIMARY KEY (id),
    CONSTRAINT uk_sla_holidays_calendar_date UNIQUE (calendar_id, holiday_on),
    CONSTRAINT fk_sla_holidays_calendar_id FOREIGN KEY (calendar_id) REFERENCES sla_calendars (id)
);

-- Versioned: a policy used by a tracking row is never edited; a change is a new row.
CREATE TABLE sla_policies (
    id                   uuid          NOT NULL,
    priority_id          uuid          NOT NULL,
    calendar_id          uuid,
    timing_mode          varchar(30)   NOT NULL,
    target_response_seconds   bigint,
    target_resolution_seconds bigint   NOT NULL,
    waiting_pauses_clock boolean       NOT NULL,
    warning_pct          integer       NOT NULL,
    critical_pct         integer       NOT NULL,
    -- Ordered escalation % list, e.g. '50,75,100' (no array columns, DATABASE_ARCHITECTURE.md §1).
    escalation_thresholds varchar(100),
    effective_from       timestamptz   NOT NULL,
    is_active            boolean       NOT NULL,
    created_at           timestamptz   NOT NULL,
    created_by           varchar(100)  NOT NULL,
    updated_at           timestamptz   NOT NULL,
    updated_by           varchar(100)  NOT NULL,
    version              bigint        NOT NULL,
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
        escalation_thresholds ~ '^[0-9]{1,3}(,[0-9]{1,3})*$'),
    CONSTRAINT ck_sla_policies_version CHECK (version >= 0)
);

CREATE INDEX ix_sla_policies_priority_id ON sla_policies (priority_id);
CREATE INDEX ix_sla_policies_calendar_id ON sla_policies (calendar_id);
-- One active policy per (priority, calendar); "no calendar" counts as one calendar.
CREATE UNIQUE INDEX uk_sla_policies_active ON sla_policies
    (priority_id, (COALESCE(calendar_id, '00000000-0000-0000-0000-000000000000'::uuid)))
    WHERE is_active;

-- One tracking row per resolution cycle; policy_id is the version used (NULL = not configured).
CREATE TABLE sla_tracking (
    id                   uuid          NOT NULL,
    cycle_id             uuid          NOT NULL,
    ticket_id            uuid          NOT NULL,
    policy_id            uuid,
    cycle_started_at     timestamptz   NOT NULL,
    first_response_at    timestamptz,
    investigation_started_at timestamptz,
    resolved_at          timestamptz,
    deadline_at          timestamptz,
    response_deadline_at timestamptz,
    consumed_seconds     bigint        NOT NULL,
    waiting_seconds      bigint        NOT NULL,
    paused_since         timestamptz,
    breached_at          timestamptz,
    sla_state            varchar(30)   NOT NULL,
    last_evaluated_at    timestamptz,
    created_at           timestamptz   NOT NULL,
    created_by           varchar(100)  NOT NULL,
    updated_at           timestamptz   NOT NULL,
    updated_by           varchar(100)  NOT NULL,
    version              bigint        NOT NULL,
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
