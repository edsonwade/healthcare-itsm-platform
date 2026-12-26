-- Demo data (TASK-049), PostgreSQL. Everything here is invented.
-- Loaded only when spring.flyway.locations includes classpath:db/demo/{vendor}
-- (infrastructure/docker-compose.demo.yml). Meant for an empty database of its own.
-- Repeatable and idempotent: rows already present are left untouched.
-- No SLA calendar or policy: targets are the owner's to configure, so every ticket is NOT_CONFIGURED.
-- Paired with db/demo/oracle/R__demo_data.sql.

INSERT INTO ticket_categories
    (id, parent_id, name, description, is_active, sort_order, created_at, created_by, updated_at, updated_by, version)
VALUES
    ('0193d000-0000-7000-8000-000000000101', NULL, 'Network (demo)', 'Invented category', true, 1, CURRENT_TIMESTAMP, 'demo', CURRENT_TIMESTAMP, 'demo', 0),
    ('0193d000-0000-7000-8000-000000000102', NULL, 'Workstation (demo)', 'Invented category', true, 2, CURRENT_TIMESTAMP, 'demo', CURRENT_TIMESTAMP, 'demo', 0),
    ('0193d000-0000-7000-8000-000000000103', NULL, 'Email (demo)', 'Invented category', true, 3, CURRENT_TIMESTAMP, 'demo', CURRENT_TIMESTAMP, 'demo', 0)
ON CONFLICT DO NOTHING;

INSERT INTO tags (id, name, color_token, created_at, created_by, updated_at, updated_by, version)
VALUES
    ('0193d000-0000-7000-8000-000000000201', 'demo', NULL, CURRENT_TIMESTAMP, 'demo', CURRENT_TIMESTAMP, 'demo', 0),
    ('0193d000-0000-7000-8000-000000000202', 'demo-vpn', NULL, CURRENT_TIMESTAMP, 'demo', CURRENT_TIMESTAMP, 'demo', 0)
ON CONFLICT DO NOTHING;

INSERT INTO tickets
    (id, easyvista_reference, subject, description, requester_name, category_id, priority_code, status,
     received_at, investigation_at, resolved_at, created_at, created_by, updated_at, updated_by, version)
SELECT v.id::uuid, v.reference, v.subject, v.description, v.requester, v.category::uuid, v.priority, v.status,
       CURRENT_TIMESTAMP - make_interval(hours => v.age),
       CASE WHEN v.status IN ('IN_PROGRESS', 'WAITING', 'RESOLVED')
            THEN CURRENT_TIMESTAMP - make_interval(hours => v.age - 1) END,
       CASE WHEN v.status = 'RESOLVED' THEN CURRENT_TIMESTAMP - make_interval(hours => v.age - 3) END,
       CURRENT_TIMESTAMP - make_interval(hours => v.age), 'demo',
       CURRENT_TIMESTAMP - make_interval(hours => v.age), 'demo', 0
FROM (VALUES
    ('0193d000-0000-7000-8000-000000000301', 'DEMO-0001', 'VPN disconnects every hour', 'The tunnel drops after about sixty minutes.', 'Demo User One', '0193d000-0000-7000-8000-000000000101', 'P2', 'IN_PROGRESS', 8),
    ('0193d000-0000-7000-8000-000000000302', 'DEMO-0002', 'Laptop does not wake from sleep', 'The screen stays black after opening the lid.', 'Demo User Two', '0193d000-0000-7000-8000-000000000102', 'P3', 'TO_DO', 20),
    ('0193d000-0000-7000-8000-000000000303', 'DEMO-0003', 'Mailbox is full', 'New messages are refused.', 'Demo User Three', '0193d000-0000-7000-8000-000000000103', 'P4', 'NEW', 2),
    ('0193d000-0000-7000-8000-000000000304', 'DEMO-0004', 'Meeting room network socket is dead', 'No link light on the second socket.', 'Demo User Four', '0193d000-0000-7000-8000-000000000101', 'P3', 'WAITING', 30),
    ('0193d000-0000-7000-8000-000000000305', 'DEMO-0005', 'Calendar does not sync on the phone', 'Meetings created on the computer are missing.', 'Demo User One', '0193d000-0000-7000-8000-000000000103', 'P3', 'RESOLVED', 72),
    ('0193d000-0000-7000-8000-000000000306', 'DEMO-0006', 'Shared printer queue is stuck', 'Documents stay in the queue and nothing prints.', 'Demo User Two', '0193d000-0000-7000-8000-000000000102', 'P1', 'NEW', 1)
) AS v(id, reference, subject, description, requester, category, priority, status, age)
ON CONFLICT DO NOTHING;

INSERT INTO ticket_tags (ticket_id, tag_id, created_at, created_by)
SELECT t.id, '0193d000-0000-7000-8000-000000000201'::uuid, t.created_at, 'demo'
FROM tickets t WHERE t.created_by = 'demo'
ON CONFLICT DO NOTHING;

-- What registering and moving a ticket would have written.
INSERT INTO ticket_status_history
    (id, ticket_id, previous_status, new_status, changed_at, changed_by, created_at, created_by)
SELECT md5(t.id::text || 'registered')::uuid, t.id, NULL, 'NEW', t.received_at, 'demo', t.received_at, 'demo'
FROM tickets t WHERE t.created_by = 'demo'
ON CONFLICT DO NOTHING;

INSERT INTO ticket_status_history
    (id, ticket_id, previous_status, new_status, changed_at, changed_by, created_at, created_by)
SELECT md5(t.id::text || 'moved')::uuid, t.id, 'NEW', t.status,
       t.received_at + interval '30 minutes', 'demo', t.received_at + interval '30 minutes', 'demo'
FROM tickets t WHERE t.created_by = 'demo' AND t.status <> 'NEW'
ON CONFLICT DO NOTHING;

INSERT INTO ticket_resolution_cycles
    (id, ticket_id, cycle_number, opened_at, closed_at, created_at, created_by, updated_at, updated_by, version)
SELECT md5(t.id::text || 'cycle')::uuid, t.id, 1, t.received_at, t.resolved_at,
       t.received_at, 'demo', t.received_at, 'demo', 0
FROM tickets t WHERE t.created_by = 'demo'
ON CONFLICT DO NOTHING;

INSERT INTO ticket_time_entries
    (id, ticket_id, cycle_id, status, entered_at, exited_at, duration_seconds,
     created_at, created_by, updated_at, updated_by)
SELECT md5(t.id::text || 'time-new')::uuid, t.id, md5(t.id::text || 'cycle')::uuid, 'NEW', t.received_at,
       CASE WHEN t.status <> 'NEW' THEN t.received_at + interval '30 minutes' END,
       CASE WHEN t.status <> 'NEW' THEN 1800 END,
       t.received_at, 'demo', t.received_at, 'demo'
FROM tickets t WHERE t.created_by = 'demo'
ON CONFLICT DO NOTHING;

INSERT INTO ticket_time_entries
    (id, ticket_id, cycle_id, status, entered_at, created_at, created_by, updated_at, updated_by)
SELECT md5(t.id::text || 'time-current')::uuid, t.id, md5(t.id::text || 'cycle')::uuid, t.status,
       t.received_at + interval '30 minutes', t.received_at, 'demo', t.received_at, 'demo'
FROM tickets t WHERE t.created_by = 'demo' AND t.status <> 'NEW'
ON CONFLICT DO NOTHING;

INSERT INTO sla_tracking
    (id, cycle_id, ticket_id, cycle_started_at, resolved_at, consumed_seconds, waiting_seconds, sla_state,
     created_at, created_by, updated_at, updated_by, version)
SELECT md5(t.id::text || 'sla')::uuid, md5(t.id::text || 'cycle')::uuid, t.id, t.received_at, t.resolved_at,
       0, 0, 'NOT_CONFIGURED', t.received_at, 'demo', t.received_at, 'demo', 0
FROM tickets t WHERE t.created_by = 'demo'
ON CONFLICT DO NOTHING;

INSERT INTO ticket_resolutions
    (id, cycle_id, ticket_id, resolved_at, resolved_by, summary, root_cause, solution,
     calendar_seconds, sla_outcome, created_at, created_by)
SELECT md5(t.id::text || 'resolution')::uuid, md5(t.id::text || 'cycle')::uuid, t.id, t.resolved_at, 'demo',
       'Account added again on the phone', 'The phone kept an expired sign-in.',
       'Removed the account from the phone and added it again.', 10800, 'NOT_CONFIGURED', t.resolved_at, 'demo'
FROM tickets t WHERE t.created_by = 'demo' AND t.status = 'RESOLVED'
ON CONFLICT DO NOTHING;

INSERT INTO knowledge_articles
    (id, title, summary, problem, solution, category_id, article_status, published_at,
     created_at, created_by, updated_at, updated_by, version)
VALUES
    ('0193d000-0000-7000-8000-000000000401', 'Calendar stops syncing on a phone',
     'Add the account again when the sign-in has expired.', 'Meetings are missing on the phone.',
     'Remove the mail account from the phone, then add it again.', '0193d000-0000-7000-8000-000000000103',
     'PUBLISHED', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 'demo', CURRENT_TIMESTAMP, 'demo', 0)
ON CONFLICT DO NOTHING;
