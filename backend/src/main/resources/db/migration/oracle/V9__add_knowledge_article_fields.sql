-- V9 knowledge articles: the three Doc §3.13 fields V6 left out (symptoms, technical environment,
-- troubleshooting steps), covered by the article full-text search.
-- Paired with db/migration/postgresql/V9__add_knowledge_article_fields.sql.
-- Existing rows keep every value; the new columns are optional and start empty.

ALTER TABLE knowledge_articles ADD (
    symptoms              CLOB,
    technical_environment CLOB,
    troubleshooting_steps CLOB
);

-- The CONTEXT index is derived from the article text: it is rebuilt with the new column list.
DROP INDEX ix_ka_search;

-- DELIMITER NEWLINE: the default wraps each column in <COLUMN_NAME> tags, which a CONTEXT index
-- without a section group indexes as words ("solution" would match every article).
BEGIN
    CTX_DDL.DROP_PREFERENCE('ka_search_ds');
    CTX_DDL.CREATE_PREFERENCE('ka_search_ds', 'MULTI_COLUMN_DATASTORE');
    CTX_DDL.SET_ATTRIBUTE('ka_search_ds', 'COLUMNS',
        'title, summary, problem, symptoms, root_cause, solution, technical_environment, '
        || 'troubleshooting_steps, workaround');
    CTX_DDL.SET_ATTRIBUTE('ka_search_ds', 'DELIMITER', 'NEWLINE');
END;
/

-- EMPTY_STOPLIST: no word is left out, as with the PostgreSQL configuration 'simple' (multilingual text).
CREATE INDEX ix_ka_search ON knowledge_articles (title)
    INDEXTYPE IS CTXSYS.CONTEXT
    PARAMETERS ('DATASTORE ka_search_ds STOPLIST CTXSYS.EMPTY_STOPLIST SYNC (ON COMMIT)');
