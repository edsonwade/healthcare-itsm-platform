-- V3 ticket module: tickets, tags, status history, comments, attachments, favorites (Oracle 19c+ / 23ai).
-- Paired with db/migration/postgresql/V3__create_ticket_tables.sql (same structure and names).
-- Lifecycle states: APPLICATION_ARCHITECTURE.md §3. Tickets are archived, never deleted, and
-- no foreign key cascades deletes (DATABASE_ARCHITECTURE.md §4).

CREATE TABLE tickets (
    id                   RAW(16)                   NOT NULL,
    easyvista_reference  VARCHAR2(50 CHAR)         NOT NULL,
    subject              VARCHAR2(255 CHAR)        NOT NULL,
    description          CLOB,
    error_message        CLOB,
    requester_name       VARCHAR2(150 CHAR),
    category_id          RAW(16),
    subcategory_id       RAW(16),
    priority_code        VARCHAR2(2 CHAR)          NOT NULL,
    status               VARCHAR2(30 CHAR)         NOT NULL,
    analyst_id           RAW(16),
    received_at          TIMESTAMP WITH TIME ZONE  NOT NULL,
    first_response_at    TIMESTAMP WITH TIME ZONE,
    investigation_at     TIMESTAMP WITH TIME ZONE,
    resolved_at          TIMESTAMP WITH TIME ZONE,
    archived_at          TIMESTAMP WITH TIME ZONE,
    status_before_archive VARCHAR2(30 CHAR),
    created_at           TIMESTAMP WITH TIME ZONE  NOT NULL,
    created_by           VARCHAR2(100 CHAR)        NOT NULL,
    updated_at           TIMESTAMP WITH TIME ZONE  NOT NULL,
    updated_by           VARCHAR2(100 CHAR)        NOT NULL,
    version              NUMBER(19)                NOT NULL,
    CONSTRAINT pk_tickets PRIMARY KEY (id),
    CONSTRAINT uk_tickets_ev_ref UNIQUE (easyvista_reference),
    CONSTRAINT fk_tickets_category_id FOREIGN KEY (category_id) REFERENCES ticket_categories (id),
    CONSTRAINT fk_tickets_subcategory_id FOREIGN KEY (subcategory_id) REFERENCES ticket_categories (id),
    CONSTRAINT fk_tickets_priority_code FOREIGN KEY (priority_code) REFERENCES ticket_priorities (code),
    CONSTRAINT fk_tickets_analyst_id FOREIGN KEY (analyst_id) REFERENCES analysts (id),
    CONSTRAINT ck_tickets_status CHECK (status IN
        ('NEW', 'TO_DO', 'IN_PROGRESS', 'WAITING', 'RESOLVED', 'REOPENED', 'ARCHIVED')),
    CONSTRAINT ck_tickets_priority CHECK (priority_code IN ('P1', 'P2', 'P3', 'P4', 'P5')),
    -- Status restored by "unarchive": any state except ARCHIVED, set only while archived.
    CONSTRAINT ck_tickets_prev_status CHECK (status_before_archive IN
        ('NEW', 'TO_DO', 'IN_PROGRESS', 'WAITING', 'RESOLVED', 'REOPENED')),
    CONSTRAINT ck_tickets_archived CHECK (
        (status = 'ARCHIVED' AND archived_at IS NOT NULL AND status_before_archive IS NOT NULL)
        OR (status <> 'ARCHIVED' AND archived_at IS NULL AND status_before_archive IS NULL)),
    CONSTRAINT ck_tickets_subcategory CHECK (subcategory_id IS NULL OR category_id IS NOT NULL),
    CONSTRAINT ck_tickets_version CHECK (version >= 0)
);

-- Kanban/dashboard indexes (DATABASE_ARCHITECTURE.md §6); each FK column leads an index.
CREATE INDEX ix_tickets_status_priority ON tickets (status, priority_code);
CREATE INDEX ix_tickets_priority_code ON tickets (priority_code);
CREATE INDEX ix_tickets_analyst_status ON tickets (analyst_id, status);
CREATE INDEX ix_tickets_category_id ON tickets (category_id);
CREATE INDEX ix_tickets_subcategory_id ON tickets (subcategory_id);
CREATE INDEX ix_tickets_received_at ON tickets (received_at);

-- Join table: the composite primary key also indexes ticket_id.
CREATE TABLE ticket_tags (
    ticket_id            RAW(16)                   NOT NULL,
    tag_id               RAW(16)                   NOT NULL,
    created_at           TIMESTAMP WITH TIME ZONE  NOT NULL,
    created_by           VARCHAR2(100 CHAR)        NOT NULL,
    CONSTRAINT pk_ticket_tags PRIMARY KEY (ticket_id, tag_id),
    CONSTRAINT fk_ticket_tags_ticket_id FOREIGN KEY (ticket_id) REFERENCES tickets (id),
    CONSTRAINT fk_ticket_tags_tag_id FOREIGN KEY (tag_id) REFERENCES tags (id)
);

CREATE INDEX ix_ticket_tags_tag_id ON ticket_tags (tag_id);

-- Append-only: one row per transition, no updated_* columns. previous_status is NULL only
-- for the row written when the ticket is registered.
CREATE TABLE ticket_status_history (
    id                   RAW(16)                   NOT NULL,
    ticket_id            RAW(16)                   NOT NULL,
    previous_status      VARCHAR2(30 CHAR),
    new_status           VARCHAR2(30 CHAR)         NOT NULL,
    changed_at           TIMESTAMP WITH TIME ZONE  NOT NULL,
    changed_by           VARCHAR2(100 CHAR)        NOT NULL,
    reason               VARCHAR2(500 CHAR),
    change_note          VARCHAR2(2000 CHAR),
    created_at           TIMESTAMP WITH TIME ZONE  NOT NULL,
    created_by           VARCHAR2(100 CHAR)        NOT NULL,
    CONSTRAINT pk_ticket_status_history PRIMARY KEY (id),
    CONSTRAINT fk_status_history_ticket_id FOREIGN KEY (ticket_id) REFERENCES tickets (id),
    CONSTRAINT ck_status_history_prev CHECK (previous_status IN
        ('NEW', 'TO_DO', 'IN_PROGRESS', 'WAITING', 'RESOLVED', 'REOPENED', 'ARCHIVED')),
    CONSTRAINT ck_status_history_new CHECK (new_status IN
        ('NEW', 'TO_DO', 'IN_PROGRESS', 'WAITING', 'RESOLVED', 'REOPENED', 'ARCHIVED')),
    CONSTRAINT ck_status_history_changed CHECK (previous_status IS NULL OR previous_status <> new_status)
);

CREATE INDEX ix_status_history_ticket_at ON ticket_status_history (ticket_id, changed_at);

CREATE TABLE ticket_comments (
    id                   RAW(16)                   NOT NULL,
    ticket_id            RAW(16)                   NOT NULL,
    body                 CLOB                      NOT NULL,
    created_at           TIMESTAMP WITH TIME ZONE  NOT NULL,
    created_by           VARCHAR2(100 CHAR)        NOT NULL,
    updated_at           TIMESTAMP WITH TIME ZONE  NOT NULL,
    updated_by           VARCHAR2(100 CHAR)        NOT NULL,
    version              NUMBER(19)                NOT NULL,
    CONSTRAINT pk_ticket_comments PRIMARY KEY (id),
    CONSTRAINT fk_ticket_comments_ticket_id FOREIGN KEY (ticket_id) REFERENCES tickets (id),
    CONSTRAINT ck_ticket_comments_version CHECK (version >= 0)
);

CREATE INDEX ix_ticket_comments_ticket_at ON ticket_comments (ticket_id, created_at);

-- Metadata only; the file lives under app.attachments.root (SECURITY_ARCHITECTURE.md §6).
-- storage_key is the generated relative path, never the user's file name.
CREATE TABLE ticket_attachments (
    id                   RAW(16)                   NOT NULL,
    ticket_id            RAW(16)                   NOT NULL,
    original_name        VARCHAR2(255 CHAR)        NOT NULL,
    storage_key          VARCHAR2(200 CHAR)        NOT NULL,
    content_type         VARCHAR2(100 CHAR)        NOT NULL,
    size_bytes           NUMBER(19)                NOT NULL,
    sha256_checksum      VARCHAR2(64 CHAR)         NOT NULL,
    created_at           TIMESTAMP WITH TIME ZONE  NOT NULL,
    created_by           VARCHAR2(100 CHAR)        NOT NULL,
    CONSTRAINT pk_ticket_attachments PRIMARY KEY (id),
    CONSTRAINT uk_ticket_attach_storage_key UNIQUE (storage_key),
    CONSTRAINT fk_ticket_attach_ticket_id FOREIGN KEY (ticket_id) REFERENCES tickets (id),
    CONSTRAINT ck_ticket_attach_size CHECK (size_bytes > 0),
    CONSTRAINT ck_ticket_attach_sha256 CHECK (LENGTH(sha256_checksum) = 64)
);

CREATE INDEX ix_ticket_attach_ticket_id ON ticket_attachments (ticket_id);

-- A favorite points to exactly one ticket or one knowledge article. The foreign key to
-- knowledge_articles is added by the migration that creates that table (TASK-007).
CREATE TABLE favorites (
    id                   RAW(16)                   NOT NULL,
    app_user_id          RAW(16)                   NOT NULL,
    ticket_id            RAW(16),
    knowledge_article_id RAW(16),
    created_at           TIMESTAMP WITH TIME ZONE  NOT NULL,
    created_by           VARCHAR2(100 CHAR)        NOT NULL,
    CONSTRAINT pk_favorites PRIMARY KEY (id),
    CONSTRAINT fk_favorites_app_user_id FOREIGN KEY (app_user_id) REFERENCES app_users (id),
    CONSTRAINT fk_favorites_ticket_id FOREIGN KEY (ticket_id) REFERENCES tickets (id),
    CONSTRAINT ck_favorites_one_target CHECK (
        (ticket_id IS NOT NULL AND knowledge_article_id IS NULL)
        OR (ticket_id IS NULL AND knowledge_article_id IS NOT NULL))
);

CREATE INDEX ix_favorites_app_user_id ON favorites (app_user_id);
CREATE INDEX ix_favorites_ticket_id ON favorites (ticket_id);
CREATE INDEX ix_favorites_article_id ON favorites (knowledge_article_id);
-- One favorite per user and target. Function-based twins of the PostgreSQL partial indexes:
-- rows where both expressions are NULL are not indexed, so the other target kind never collides.
CREATE UNIQUE INDEX uk_favorites_user_ticket ON favorites (
    CASE WHEN ticket_id IS NOT NULL THEN app_user_id END,
    CASE WHEN ticket_id IS NOT NULL THEN ticket_id END);
CREATE UNIQUE INDEX uk_favorites_user_article ON favorites (
    CASE WHEN knowledge_article_id IS NOT NULL THEN app_user_id END,
    CASE WHEN knowledge_article_id IS NOT NULL THEN knowledge_article_id END);
