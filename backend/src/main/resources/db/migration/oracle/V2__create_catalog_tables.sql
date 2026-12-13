-- V2 catalog module: priorities P1-P5, categories/subcategories and tags (Oracle 19c+ / 23ai).
-- Paired with db/migration/postgresql/V2__create_catalog_tables.sql (same structure and names).
-- No SLA durations here: SLA targets are configured by the user (SLA_ARCHITECTURE.md).

CREATE TABLE ticket_priorities (
    id                   RAW(16)                   NOT NULL,
    code                 VARCHAR2(2 CHAR)          NOT NULL,
    label                VARCHAR2(50 CHAR)         NOT NULL,
    level_name           VARCHAR2(30 CHAR)         NOT NULL,
    color_token          VARCHAR2(30 CHAR)         NOT NULL,
    sort_order           NUMBER(10)                NOT NULL,
    created_at           TIMESTAMP WITH TIME ZONE  NOT NULL,
    created_by           VARCHAR2(100 CHAR)        NOT NULL,
    updated_at           TIMESTAMP WITH TIME ZONE  NOT NULL,
    updated_by           VARCHAR2(100 CHAR)        NOT NULL,
    version              NUMBER(19)                NOT NULL,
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
    id                   RAW(16)                   NOT NULL,
    parent_id            RAW(16),
    name                 VARCHAR2(100 CHAR)        NOT NULL,
    description          VARCHAR2(500 CHAR),
    is_active            NUMBER(1)                 NOT NULL,
    sort_order           NUMBER(10)                NOT NULL,
    created_at           TIMESTAMP WITH TIME ZONE  NOT NULL,
    created_by           VARCHAR2(100 CHAR)        NOT NULL,
    updated_at           TIMESTAMP WITH TIME ZONE  NOT NULL,
    updated_by           VARCHAR2(100 CHAR)        NOT NULL,
    version              NUMBER(19)                NOT NULL,
    CONSTRAINT pk_ticket_categories PRIMARY KEY (id),
    CONSTRAINT fk_ticket_categories_parent FOREIGN KEY (parent_id) REFERENCES ticket_categories (id),
    CONSTRAINT ck_ticket_categories_not_self CHECK (parent_id IS NULL OR parent_id <> id),
    CONSTRAINT ck_ticket_categories_active CHECK (is_active IN (0, 1)),
    CONSTRAINT ck_ticket_categories_version CHECK (version >= 0)
);

-- Unique name per parent, case-insensitive; top-level names (parent NULL) are unique as well.
-- Function-based twin of the PostgreSQL expression index. ix_ticket_categories_parent
-- indexes the foreign key column itself.
CREATE UNIQUE INDEX uk_ticket_categories_name
    ON ticket_categories (NVL(parent_id, HEXTORAW('00000000000000000000000000000000')), LOWER(name));
CREATE INDEX ix_ticket_categories_parent ON ticket_categories (parent_id);

CREATE TABLE tags (
    id                   RAW(16)                   NOT NULL,
    name                 VARCHAR2(50 CHAR)         NOT NULL,
    color_token          VARCHAR2(30 CHAR),
    created_at           TIMESTAMP WITH TIME ZONE  NOT NULL,
    created_by           VARCHAR2(100 CHAR)        NOT NULL,
    updated_at           TIMESTAMP WITH TIME ZONE  NOT NULL,
    updated_by           VARCHAR2(100 CHAR)        NOT NULL,
    version              NUMBER(19)                NOT NULL,
    CONSTRAINT pk_tags PRIMARY KEY (id),
    CONSTRAINT ck_tags_version CHECK (version >= 0)
);

-- Tag names are unique regardless of case ("VPN" = "vpn").
CREATE UNIQUE INDEX uk_tags_name_ci ON tags (LOWER(name));

-- Fixed priority codes (SLA_ARCHITECTURE.md §1). Labels and colors stay editable by the user.
-- One INSERT per row: multi-row VALUES is not available before Oracle 23ai.
INSERT INTO ticket_priorities
    (id, code, label, level_name, color_token, sort_order, created_at, created_by, updated_at, updated_by, version)
VALUES
    (HEXTORAW('01938F00000070008000000000000001'), 'P1', 'Critical', 'CRITICAL', 'priority-p1', 1, CURRENT_TIMESTAMP, 'system', CURRENT_TIMESTAMP, 'system', 0);
INSERT INTO ticket_priorities
    (id, code, label, level_name, color_token, sort_order, created_at, created_by, updated_at, updated_by, version)
VALUES
    (HEXTORAW('01938F00000070008000000000000002'), 'P2', 'High', 'HIGH', 'priority-p2', 2, CURRENT_TIMESTAMP, 'system', CURRENT_TIMESTAMP, 'system', 0);
INSERT INTO ticket_priorities
    (id, code, label, level_name, color_token, sort_order, created_at, created_by, updated_at, updated_by, version)
VALUES
    (HEXTORAW('01938F00000070008000000000000003'), 'P3', 'Medium', 'MEDIUM', 'priority-p3', 3, CURRENT_TIMESTAMP, 'system', CURRENT_TIMESTAMP, 'system', 0);
INSERT INTO ticket_priorities
    (id, code, label, level_name, color_token, sort_order, created_at, created_by, updated_at, updated_by, version)
VALUES
    (HEXTORAW('01938F00000070008000000000000004'), 'P4', 'Low', 'LOW', 'priority-p4', 4, CURRENT_TIMESTAMP, 'system', CURRENT_TIMESTAMP, 'system', 0);
INSERT INTO ticket_priorities
    (id, code, label, level_name, color_token, sort_order, created_at, created_by, updated_at, updated_by, version)
VALUES
    (HEXTORAW('01938F00000070008000000000000005'), 'P5', 'Very Low', 'VERY_LOW', 'priority-p5', 5, CURRENT_TIMESTAMP, 'system', CURRENT_TIMESTAMP, 'system', 0);
