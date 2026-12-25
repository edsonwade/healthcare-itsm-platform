-- V10 full-text search of tickets, investigations and resolutions: the correction V9 made for articles.
-- Paired with db/migration/postgresql/V10__rebuild_ticket_search_indexes.sql (nothing to correct there).
-- The CONTEXT indexes are derived from the rows, which are not touched. Rebuilding reads every row of
-- the three tables, so on a large database this migration takes time.

DROP INDEX ix_tickets_search;
DROP INDEX ix_investigations_search;
DROP INDEX ix_resolutions_search;

-- DELIMITER NEWLINE: the default wraps each column in <COLUMN_NAME> tags, which a CONTEXT index
-- without a section group indexes as words ("subject" would match every ticket).
BEGIN
    CTX_DDL.SET_ATTRIBUTE('tickets_search_ds', 'DELIMITER', 'NEWLINE');
    CTX_DDL.SET_ATTRIBUTE('investigations_search_ds', 'DELIMITER', 'NEWLINE');
    CTX_DDL.SET_ATTRIBUTE('resolutions_search_ds', 'DELIMITER', 'NEWLINE');
END;
/

-- EMPTY_STOPLIST: no word is left out, as with the PostgreSQL configuration 'simple' (multilingual text).
CREATE INDEX ix_tickets_search ON tickets (subject)
    INDEXTYPE IS CTXSYS.CONTEXT
    PARAMETERS ('DATASTORE tickets_search_ds STOPLIST CTXSYS.EMPTY_STOPLIST SYNC (ON COMMIT)');

CREATE INDEX ix_investigations_search ON ticket_investigations (title)
    INDEXTYPE IS CTXSYS.CONTEXT
    PARAMETERS ('DATASTORE investigations_search_ds STOPLIST CTXSYS.EMPTY_STOPLIST SYNC (ON COMMIT)');

CREATE INDEX ix_resolutions_search ON ticket_resolutions (summary)
    INDEXTYPE IS CTXSYS.CONTEXT
    PARAMETERS ('DATASTORE resolutions_search_ds STOPLIST CTXSYS.EMPTY_STOPLIST SYNC (ON COMMIT)');
