-- Demo data (TASK-049), Oracle. Everything here is invented.
-- Loaded only when spring.flyway.locations includes classpath:db/demo/{vendor}.
-- Repeatable and idempotent: rows already present are left untouched.
-- No SLA calendar or policy: targets are the owner's to configure, so every ticket is NOT_CONFIGURED.
-- Paired with db/demo/postgresql/R__demo_data.sql.

INSERT INTO ticket_categories
    (id, parent_id, name, description, is_active, sort_order, created_at, created_by, updated_at, updated_by, version)
SELECT v.id, NULL, v.name, 'Invented category', 1, v.sort_order, SYSTIMESTAMP, 'demo', SYSTIMESTAMP, 'demo', 0
FROM (
    SELECT HEXTORAW('0193D000000070008000000000000101') AS id, 'Network (demo)' AS name, 1 AS sort_order FROM dual
    UNION ALL SELECT HEXTORAW('0193D000000070008000000000000102'), 'Workstation (demo)', 2 FROM dual
    UNION ALL SELECT HEXTORAW('0193D000000070008000000000000103'), 'Email (demo)', 3 FROM dual
) v
WHERE NOT EXISTS (SELECT 1 FROM ticket_categories c WHERE c.id = v.id);

INSERT INTO tags (id, name, color_token, created_at, created_by, updated_at, updated_by, version)
SELECT v.id, v.name, NULL, SYSTIMESTAMP, 'demo', SYSTIMESTAMP, 'demo', 0
FROM (
    SELECT HEXTORAW('0193D000000070008000000000000201') AS id, 'demo' AS name FROM dual
    UNION ALL SELECT HEXTORAW('0193D000000070008000000000000202'), 'demo-vpn' FROM dual
) v
WHERE NOT EXISTS (SELECT 1 FROM tags g WHERE g.id = v.id);

INSERT INTO tickets
    (id, easyvista_reference, subject, description, requester_name, category_id, priority_code, status,
     received_at, investigation_at, resolved_at, created_at, created_by, updated_at, updated_by, version)
SELECT v.id, v.reference, v.subject, v.description, v.requester, v.category, v.priority, v.status,
       SYSTIMESTAMP - NUMTODSINTERVAL(v.age, 'HOUR'),
       CASE WHEN v.status IN ('IN_PROGRESS', 'WAITING', 'RESOLVED')
            THEN SYSTIMESTAMP - NUMTODSINTERVAL(v.age - 1, 'HOUR') END,
       CASE WHEN v.status = 'RESOLVED' THEN SYSTIMESTAMP - NUMTODSINTERVAL(v.age - 3, 'HOUR') END,
       SYSTIMESTAMP - NUMTODSINTERVAL(v.age, 'HOUR'), 'demo',
       SYSTIMESTAMP - NUMTODSINTERVAL(v.age, 'HOUR'), 'demo', 0
FROM (
    SELECT HEXTORAW('0193D000000070008000000000000301') AS id, 'DEMO-0001' AS reference,
           'VPN disconnects every hour' AS subject, 'The tunnel drops after about sixty minutes.' AS description,
           'Demo User One' AS requester, HEXTORAW('0193D000000070008000000000000101') AS category,
           'P2' AS priority, 'IN_PROGRESS' AS status, 8 AS age FROM dual
    UNION ALL SELECT HEXTORAW('0193D000000070008000000000000302'), 'DEMO-0002', 'Laptop does not wake from sleep',
           'The screen stays black after opening the lid.', 'Demo User Two',
           HEXTORAW('0193D000000070008000000000000102'), 'P3', 'TO_DO', 20 FROM dual
    UNION ALL SELECT HEXTORAW('0193D000000070008000000000000303'), 'DEMO-0003', 'Mailbox is full',
           'New messages are refused.', 'Demo User Three',
           HEXTORAW('0193D000000070008000000000000103'), 'P4', 'NEW', 2 FROM dual
    UNION ALL SELECT HEXTORAW('0193D000000070008000000000000304'), 'DEMO-0004', 'Meeting room network socket is dead',
           'No link light on the second socket.', 'Demo User Four',
           HEXTORAW('0193D000000070008000000000000101'), 'P3', 'WAITING', 30 FROM dual
    UNION ALL SELECT HEXTORAW('0193D000000070008000000000000305'), 'DEMO-0005', 'Calendar does not sync on the phone',
           'Meetings created on the computer are missing.', 'Demo User One',
           HEXTORAW('0193D000000070008000000000000103'), 'P3', 'RESOLVED', 72 FROM dual
    UNION ALL SELECT HEXTORAW('0193D000000070008000000000000306'), 'DEMO-0006', 'Shared printer queue is stuck',
           'Documents stay in the queue and nothing prints.', 'Demo User Two',
           HEXTORAW('0193D000000070008000000000000102'), 'P1', 'NEW', 1 FROM dual
) v
WHERE NOT EXISTS (SELECT 1 FROM tickets t WHERE t.id = v.id OR t.easyvista_reference = v.reference);

INSERT INTO ticket_tags (ticket_id, tag_id, created_at, created_by)
SELECT t.id, HEXTORAW('0193D000000070008000000000000201'), t.created_at, 'demo'
FROM tickets t WHERE t.created_by = 'demo'
  AND NOT EXISTS (SELECT 1 FROM ticket_tags x WHERE x.ticket_id = t.id);

-- What registering and moving a ticket would have written.
INSERT INTO ticket_status_history
    (id, ticket_id, previous_status, new_status, changed_at, changed_by, created_at, created_by)
SELECT STANDARD_HASH(RAWTOHEX(t.id) || 'registered', 'MD5'), t.id, NULL, 'NEW',
       t.received_at, 'demo', t.received_at, 'demo'
FROM tickets t WHERE t.created_by = 'demo'
  AND NOT EXISTS (SELECT 1 FROM ticket_status_history h WHERE h.ticket_id = t.id AND h.previous_status IS NULL);

INSERT INTO ticket_status_history
    (id, ticket_id, previous_status, new_status, changed_at, changed_by, created_at, created_by)
SELECT STANDARD_HASH(RAWTOHEX(t.id) || 'moved', 'MD5'), t.id, 'NEW', t.status,
       t.received_at + INTERVAL '30' MINUTE, 'demo', t.received_at + INTERVAL '30' MINUTE, 'demo'
FROM tickets t WHERE t.created_by = 'demo' AND t.status <> 'NEW'
  AND NOT EXISTS (SELECT 1 FROM ticket_status_history h WHERE h.id = STANDARD_HASH(RAWTOHEX(t.id) || 'moved', 'MD5'));

INSERT INTO ticket_resolution_cycles
    (id, ticket_id, cycle_number, opened_at, closed_at, created_at, created_by, updated_at, updated_by, version)
SELECT STANDARD_HASH(RAWTOHEX(t.id) || 'cycle', 'MD5'), t.id, 1, t.received_at, t.resolved_at,
       t.received_at, 'demo', t.received_at, 'demo', 0
FROM tickets t WHERE t.created_by = 'demo'
  AND NOT EXISTS (SELECT 1 FROM ticket_resolution_cycles c WHERE c.ticket_id = t.id);

INSERT INTO ticket_time_entries
    (id, ticket_id, cycle_id, status, entered_at, exited_at, duration_seconds,
     created_at, created_by, updated_at, updated_by)
SELECT STANDARD_HASH(RAWTOHEX(t.id) || 'time-new', 'MD5'), t.id,
       STANDARD_HASH(RAWTOHEX(t.id) || 'cycle', 'MD5'), 'NEW', t.received_at,
       CASE WHEN t.status <> 'NEW' THEN t.received_at + INTERVAL '30' MINUTE END,
       CASE WHEN t.status <> 'NEW' THEN 1800 END,
       t.received_at, 'demo', t.received_at, 'demo'
FROM tickets t WHERE t.created_by = 'demo'
  AND NOT EXISTS (SELECT 1 FROM ticket_time_entries e WHERE e.id = STANDARD_HASH(RAWTOHEX(t.id) || 'time-new', 'MD5'));

INSERT INTO ticket_time_entries
    (id, ticket_id, cycle_id, status, entered_at, created_at, created_by, updated_at, updated_by)
SELECT STANDARD_HASH(RAWTOHEX(t.id) || 'time-current', 'MD5'), t.id,
       STANDARD_HASH(RAWTOHEX(t.id) || 'cycle', 'MD5'), t.status,
       t.received_at + INTERVAL '30' MINUTE, t.received_at, 'demo', t.received_at, 'demo'
FROM tickets t WHERE t.created_by = 'demo' AND t.status <> 'NEW'
  AND NOT EXISTS (SELECT 1 FROM ticket_time_entries e
                  WHERE e.id = STANDARD_HASH(RAWTOHEX(t.id) || 'time-current', 'MD5'));

INSERT INTO sla_tracking
    (id, cycle_id, ticket_id, cycle_started_at, resolved_at, consumed_seconds, waiting_seconds, sla_state,
     created_at, created_by, updated_at, updated_by, version)
SELECT STANDARD_HASH(RAWTOHEX(t.id) || 'sla', 'MD5'), STANDARD_HASH(RAWTOHEX(t.id) || 'cycle', 'MD5'), t.id,
       t.received_at, t.resolved_at, 0, 0, 'NOT_CONFIGURED', t.received_at, 'demo', t.received_at, 'demo', 0
FROM tickets t WHERE t.created_by = 'demo'
  AND NOT EXISTS (SELECT 1 FROM sla_tracking s WHERE s.ticket_id = t.id);

INSERT INTO ticket_resolutions
    (id, cycle_id, ticket_id, resolved_at, resolved_by, summary, root_cause, solution,
     calendar_seconds, sla_outcome, created_at, created_by)
SELECT STANDARD_HASH(RAWTOHEX(t.id) || 'resolution', 'MD5'), STANDARD_HASH(RAWTOHEX(t.id) || 'cycle', 'MD5'), t.id,
       t.resolved_at, 'demo', 'Account added again on the phone', 'The phone kept an expired sign-in.',
       'Removed the account from the phone and added it again.', 10800, 'NOT_CONFIGURED', t.resolved_at, 'demo'
FROM tickets t WHERE t.created_by = 'demo' AND t.status = 'RESOLVED'
  AND NOT EXISTS (SELECT 1 FROM ticket_resolutions r WHERE r.ticket_id = t.id);

INSERT INTO knowledge_articles
    (id, title, summary, problem, solution, category_id, article_status, published_at,
     created_at, created_by, updated_at, updated_by, version)
SELECT HEXTORAW('0193D000000070008000000000000401'), 'Calendar stops syncing on a phone',
       'Add the account again when the sign-in has expired.', 'Meetings are missing on the phone.',
       'Remove the mail account from the phone, then add it again.',
       HEXTORAW('0193D000000070008000000000000103'), 'PUBLISHED', SYSTIMESTAMP,
       SYSTIMESTAMP, 'demo', SYSTIMESTAMP, 'demo', 0
FROM dual
WHERE NOT EXISTS (SELECT 1 FROM knowledge_articles
                  WHERE id = HEXTORAW('0193D000000070008000000000000401'));
