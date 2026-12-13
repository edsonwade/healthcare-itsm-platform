-- V2 catalog module: priorities P1-P5, categories/subcategories and tags (PostgreSQL).
-- Paired with db/migration/oracle/V2__create_catalog_tables.sql (same structure and names).
-- No SLA durations here: SLA targets are configured by the user (SLA_ARCHITECTURE.md).

CREATE TABLE ticket_priorities (
    id                   uuid          NOT NULL,
    code                 varchar(2)    NOT NULL,
    label                varchar(50)   NOT NULL,
    level_name           varchar(30)   NOT NULL,
    color_token          varchar(30)   NOT NULL,
    sort_order           integer       NOT NULL,
    created_at           timestamptz   NOT NULL,
    created_by           varchar(100)  NOT NULL,
    updated_at           timestamptz   NOT NULL,
    updated_by           varchar(100)  NOT NULL,
    version              bigint        NOT NULL,
    CONSTRAINT pk_ticket_priorities PRIMARY KEY (id),
    CONSTRAINT uk_ticket_priorities_code UNIQUE (code),
    CONSTRAINT uk_ticket_priorities_sort UNIQUE (sort_order),
    CONSTRAINT ck_ticket_priorities_code CHECK (code IN ('P1', 'P2', 'P3', 'P4', 'P5')),
    CONSTRAINT ck_ticket_priorities_level
        CHECK (level_name IN ('CRITICAL', 'HIGH', 'MEDIUM', 'LOW', 'VERY_LOW')),
    CONSTRAINT ck_ticket_priorities_sort CHECK (sort_order BETWEEN 1 AND 5),
    CONSTRAINT ck_ticket_priorities_version CHECK (version >= 0)
);

-- Category tree: parent_id NULL = category, parent_id set = subcategory.
CREATE TABLE ticket_categories (
    id                   uuid          NOT NULL,
    parent_id            uuid,
    name                 varchar(100)  NOT NULL,
    description          varchar(500),
    is_active            boolean       NOT NULL,
    sort_order           integer       NOT NULL,
    created_at           timestamptz   NOT NULL,
    created_by           varchar(100)  NOT NULL,
    updated_at           timestamptz   NOT NULL,
    updated_by           varchar(100)  NOT NULL,
    version              bigint        NOT NULL,
    CONSTRAINT pk_ticket_categories PRIMARY KEY (id),
    CONSTRAINT fk_ticket_categories_parent FOREIGN KEY (parent_id) REFERENCES ticket_categories (id),
    CONSTRAINT ck_ticket_categories_not_self CHECK (parent_id IS NULL OR parent_id <> id),
    CONSTRAINT ck_ticket_categories_version CHECK (version >= 0)
);

-- Unique name per parent, case-insensitive; top-level names (parent NULL) are unique as well.
-- ix_ticket_categories_parent indexes the foreign key column itself.
CREATE UNIQUE INDEX uk_ticket_categories_name
    ON ticket_categories ((COALESCE(parent_id, '00000000-0000-0000-0000-000000000000'::uuid)), LOWER(name));
CREATE INDEX ix_ticket_categories_parent ON ticket_categories (parent_id);

CREATE TABLE tags (
    id                   uuid          NOT NULL,
    name                 varchar(50)   NOT NULL,
    color_token          varchar(30),
    created_at           timestamptz   NOT NULL,
    created_by           varchar(100)  NOT NULL,
    updated_at           timestamptz   NOT NULL,
    updated_by           varchar(100)  NOT NULL,
    version              bigint        NOT NULL,
    CONSTRAINT pk_tags PRIMARY KEY (id),
    CONSTRAINT ck_tags_version CHECK (version >= 0)
);

-- Tag names are unique regardless of case ("VPN" = "vpn").
CREATE UNIQUE INDEX uk_tags_name_ci ON tags (LOWER(name));

-- Fixed priority codes (SLA_ARCHITECTURE.md §1). Labels and colors stay editable by the user.
INSERT INTO ticket_priorities
    (id, code, label, level_name, color_token, sort_order, created_at, created_by, updated_at, updated_by, version)
VALUES
    ('01938f00-0000-7000-8000-000000000001', 'P1', 'Critical', 'CRITICAL', 'priority-p1', 1, CURRENT_TIMESTAMP, 'system', CURRENT_TIMESTAMP, 'system', 0),
    ('01938f00-0000-7000-8000-000000000002', 'P2', 'High',     'HIGH',     'priority-p2', 2, CURRENT_TIMESTAMP, 'system', CURRENT_TIMESTAMP, 'system', 0),
    ('01938f00-0000-7000-8000-000000000003', 'P3', 'Medium',   'MEDIUM',   'priority-p3', 3, CURRENT_TIMESTAMP, 'system', CURRENT_TIMESTAMP, 'system', 0),
    ('01938f00-0000-7000-8000-000000000004', 'P4', 'Low',      'LOW',      'priority-p4', 4, CURRENT_TIMESTAMP, 'system', CURRENT_TIMESTAMP, 'system', 0),
    ('01938f00-0000-7000-8000-000000000005', 'P5', 'Very Low', 'VERY_LOW', 'priority-p5', 5, CURRENT_TIMESTAMP, 'system', CURRENT_TIMESTAMP, 'system', 0);
