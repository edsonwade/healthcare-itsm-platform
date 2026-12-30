-- V13 notification center (TASK-052): stored notifications per user for ticket lifecycle and SLA
-- events. The realtime module owns this table. Append-only design: rows are never updated except
-- to mark them read.
-- Paired with db/migration/postgresql/V13__create_notification_tables.sql.

CREATE TABLE notifications (
    id              RAW(16)         NOT NULL,
    user_id         RAW(16)         NOT NULL,
    type            VARCHAR2(30)    NOT NULL,
    ticket_id       RAW(16),
    title           VARCHAR2(300)   NOT NULL,
    body            VARCHAR2(2000),
    group_key       VARCHAR2(100),
    is_read         NUMBER(1)       DEFAULT 0 NOT NULL,
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT pk_notifications PRIMARY KEY (id),
    CONSTRAINT fk_notif_user FOREIGN KEY (user_id) REFERENCES app_users (id),
    CONSTRAINT fk_notif_ticket FOREIGN KEY (ticket_id) REFERENCES tickets (id),
    CONSTRAINT ck_notif_type CHECK (type IN (
        'TICKET_CREATED', 'TICKET_REOPENED',
        'SLA_AT_RISK', 'SLA_BREACHED',
        'IMPORT_COMPLETED')),
    CONSTRAINT ck_notif_read CHECK (is_read IN (0, 1))
);

CREATE INDEX idx_notif_user_read ON notifications (user_id, is_read);
CREATE INDEX idx_notif_user_created ON notifications (user_id, created_at DESC);
CREATE INDEX idx_notif_ticket ON notifications (ticket_id);
CREATE INDEX idx_notif_group ON notifications (group_key);
