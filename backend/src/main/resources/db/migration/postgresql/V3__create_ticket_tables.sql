-- V3 ticket module: tickets, tags, status history, comments, attachments, favorites (PostgreSQL).
-- Paired with db/migration/oracle/V3__create_ticket_tables.sql (same structure and names).
-- Lifecycle states: APPLICATION_ARCHITECTURE.md §3. Tickets are archived, never deleted, and
-- no foreign key cascades deletes (DATABASE_ARCHITECTURE.md §4).

CREATE TABLE tickets (
    id                   uuid          NOT NULL,
    easyvista_reference  varchar(50)   NOT NULL,
    subject              varchar(255)  NOT NULL,
    description          text,
    error_message        text,
    requester_name       varchar(150),
    category_id          uuid,
    subcategory_id       uuid,
    priority_code        varchar(2)    NOT NULL,
    status               varchar(30)   NOT NULL,
    analyst_id           uuid,
    received_at          timestamptz   NOT NULL,
    first_response_at    timestamptz,
    investigation_at     timestamptz,
    resolved_at          timestamptz,
    archived_at          timestamptz,
    status_before_archive varchar(30),
    created_at           timestamptz   NOT NULL,
    created_by           varchar(100)  NOT NULL,
    updated_at           timestamptz   NOT NULL,
    updated_by           varchar(100)  NOT NULL,
    version              bigint        NOT NULL,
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
    ticket_id            uuid          NOT NULL,
    tag_id               uuid          NOT NULL,
    created_at           timestamptz   NOT NULL,
    created_by           varchar(100)  NOT NULL,
    CONSTRAINT pk_ticket_tags PRIMARY KEY (ticket_id, tag_id),
    CONSTRAINT fk_ticket_tags_ticket_id FOREIGN KEY (ticket_id) REFERENCES tickets (id),
    CONSTRAINT fk_ticket_tags_tag_id FOREIGN KEY (tag_id) REFERENCES tags (id)
);

CREATE INDEX ix_ticket_tags_tag_id ON ticket_tags (tag_id);

-- Append-only: one row per transition, no updated_* columns. previous_status is NULL only
-- for the row written when the ticket is registered.
CREATE TABLE ticket_status_history (
    id                   uuid          NOT NULL,
    ticket_id            uuid          NOT NULL,
    previous_status      varchar(30),
    new_status           varchar(30)   NOT NULL,
    changed_at           timestamptz   NOT NULL,
    changed_by           varchar(100)  NOT NULL,
    reason               varchar(500),
    change_note          varchar(2000),
    created_at           timestamptz   NOT NULL,
    created_by           varchar(100)  NOT NULL,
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
    id                   uuid          NOT NULL,
    ticket_id            uuid          NOT NULL,
    body                 text          NOT NULL,
    created_at           timestamptz   NOT NULL,
    created_by           varchar(100)  NOT NULL,
    updated_at           timestamptz   NOT NULL,
    updated_by           varchar(100)  NOT NULL,
    version              bigint        NOT NULL,
    CONSTRAINT pk_ticket_comments PRIMARY KEY (id),
    CONSTRAINT fk_ticket_comments_ticket_id FOREIGN KEY (ticket_id) REFERENCES tickets (id),
    CONSTRAINT ck_ticket_comments_version CHECK (version >= 0)
);

CREATE INDEX ix_ticket_comments_ticket_at ON ticket_comments (ticket_id, created_at);

-- Metadata only; the file lives under app.attachments.root (SECURITY_ARCHITECTURE.md §6).
-- storage_key is the generated relative path, never the user's file name.
CREATE TABLE ticket_attachments (
    id                   uuid          NOT NULL,
    ticket_id            uuid          NOT NULL,
    original_name        varchar(255)  NOT NULL,
    storage_key          varchar(200)  NOT NULL,
    content_type         varchar(100)  NOT NULL,
    size_bytes           bigint        NOT NULL,
    sha256_checksum      varchar(64)   NOT NULL,
    created_at           timestamptz   NOT NULL,
    created_by           varchar(100)  NOT NULL,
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
    id                   uuid          NOT NULL,
    app_user_id          uuid          NOT NULL,
    ticket_id            uuid,
    knowledge_article_id uuid,
    created_at           timestamptz   NOT NULL,
    created_by           varchar(100)  NOT NULL,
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
-- One favorite per user and target (partial indexes; Oracle uses function-based twins).
CREATE UNIQUE INDEX uk_favorites_user_ticket ON favorites (app_user_id, ticket_id)
    WHERE ticket_id IS NOT NULL;
CREATE UNIQUE INDEX uk_favorites_user_article ON favorites (app_user_id, knowledge_article_id)
    WHERE knowledge_article_id IS NOT NULL;
