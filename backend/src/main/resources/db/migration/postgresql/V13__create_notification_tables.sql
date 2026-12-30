-- V13 notification center (TASK-052): stored notifications per user for ticket lifecycle and SLA
-- events. The realtime module owns this table. Append-only design: rows are never updated except
-- to mark them read.
-- Paired with db/migration/oracle/V13__create_notification_tables.sql.

CREATE TABLE notifications (
    id              uuid          NOT NULL,
    user_id         uuid          NOT NULL,
    type            varchar(30)   NOT NULL,
    ticket_id       uuid,
    title           varchar(300)  NOT NULL,
    body            varchar(2000),
    group_key       varchar(100),
    is_read         boolean       NOT NULL DEFAULT FALSE,
    created_at      timestamptz   NOT NULL,
    CONSTRAINT pk_notifications PRIMARY KEY (id),
    CONSTRAINT fk_notif_user FOREIGN KEY (user_id) REFERENCES app_users (id),
    CONSTRAINT fk_notif_ticket FOREIGN KEY (ticket_id) REFERENCES tickets (id),
    CONSTRAINT ck_notif_type CHECK (type IN (
        'TICKET_CREATED', 'TICKET_REOPENED',
        'SLA_AT_RISK', 'SLA_BREACHED',
        'IMPORT_COMPLETED'))
);

CREATE INDEX idx_notif_user_read ON notifications (user_id, is_read);
CREATE INDEX idx_notif_user_created ON notifications (user_id, created_at DESC);
CREATE INDEX idx_notif_ticket ON notifications (ticket_id) WHERE ticket_id IS NOT NULL;
CREATE INDEX idx_notif_group ON notifications (group_key) WHERE group_key IS NOT NULL;
