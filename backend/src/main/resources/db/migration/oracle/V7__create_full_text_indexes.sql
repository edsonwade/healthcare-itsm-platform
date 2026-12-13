-- V7 full-text search (ADR-010, DATABASE_ARCHITECTURE.md §6) for Oracle 19c+ / 23ai.
-- Paired with db/migration/postgresql/V7__create_full_text_indexes.sql (tsvector + GIN, pg_trgm).
-- Oracle Text CONTEXT indexes kept in sync on commit. Each index covers several columns through
-- a MULTI_COLUMN_DATASTORE preference; the adapter queries CONTAINS(<indexed column>, :q, 1) > 0
-- and ranks by SCORE(1) (oracle skill). The schema owner needs the CTXAPP role (EXECUTE on CTX_DDL);
-- that is the only extra grant allowed by the oracle skill.
-- Index names stay <= 25 characters: Oracle Text derives DR$<index>$<suffix> table names from them.

BEGIN
    CTX_DDL.CREATE_PREFERENCE('tickets_search_ds', 'MULTI_COLUMN_DATASTORE');
    CTX_DDL.SET_ATTRIBUTE('tickets_search_ds', 'COLUMNS',
        'easyvista_reference, subject, description, error_message');

    CTX_DDL.CREATE_PREFERENCE('investigations_search_ds', 'MULTI_COLUMN_DATASTORE');
    CTX_DDL.SET_ATTRIBUTE('investigations_search_ds', 'COLUMNS',
        'title, root_cause, findings, symptoms, notes, actions_taken');

    CTX_DDL.CREATE_PREFERENCE('resolutions_search_ds', 'MULTI_COLUMN_DATASTORE');
    CTX_DDL.SET_ATTRIBUTE('resolutions_search_ds', 'COLUMNS', 'summary, root_cause, solution');

    CTX_DDL.CREATE_PREFERENCE('ka_search_ds', 'MULTI_COLUMN_DATASTORE');
    CTX_DDL.SET_ATTRIBUTE('ka_search_ds', 'COLUMNS',
        'title, summary, problem, root_cause, solution, workaround');
END;
/

CREATE INDEX ix_tickets_search ON tickets (subject)
    INDEXTYPE IS CTXSYS.CONTEXT PARAMETERS ('DATASTORE tickets_search_ds SYNC (ON COMMIT)');

CREATE INDEX ix_investigations_search ON ticket_investigations (title)
    INDEXTYPE IS CTXSYS.CONTEXT PARAMETERS ('DATASTORE investigations_search_ds SYNC (ON COMMIT)');

CREATE INDEX ix_resolutions_search ON ticket_resolutions (summary)
    INDEXTYPE IS CTXSYS.CONTEXT PARAMETERS ('DATASTORE resolutions_search_ds SYNC (ON COMMIT)');

CREATE INDEX ix_ka_search ON knowledge_articles (title)
    INDEXTYPE IS CTXSYS.CONTEXT PARAMETERS ('DATASTORE ka_search_ds SYNC (ON COMMIT)');
