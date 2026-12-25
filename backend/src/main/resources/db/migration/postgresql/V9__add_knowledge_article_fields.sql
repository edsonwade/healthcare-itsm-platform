-- V9 knowledge articles: the three Doc §3.13 fields V6 left out (symptoms, technical environment,
-- troubleshooting steps), covered by the article full-text search.
-- Paired with db/migration/oracle/V9__add_knowledge_article_fields.sql.
-- Existing rows keep every value; the new columns are optional and start empty.

ALTER TABLE knowledge_articles
    ADD COLUMN symptoms              text,
    ADD COLUMN technical_environment text,
    ADD COLUMN troubleshooting_steps text;

-- PostgreSQL 16 cannot change the expression of a generated column: the derived search column is
-- rebuilt from the article text (it holds no data of its own), and its GIN index with it.
ALTER TABLE knowledge_articles DROP COLUMN search_vector;
ALTER TABLE knowledge_articles ADD COLUMN search_vector tsvector GENERATED ALWAYS AS (
    setweight(to_tsvector('simple', coalesce(title, '')), 'A')
    || setweight(to_tsvector('simple', coalesce(summary, '')), 'A')
    || setweight(to_tsvector('simple', coalesce(problem, '')), 'B')
    || setweight(to_tsvector('simple', coalesce(symptoms, '')), 'B')
    || setweight(to_tsvector('simple', coalesce(root_cause, '')), 'B')
    || setweight(to_tsvector('simple', coalesce(solution, '')), 'B')
    || setweight(to_tsvector('simple', coalesce(technical_environment, '')), 'C')
    || setweight(to_tsvector('simple', coalesce(troubleshooting_steps, '')), 'C')
    || setweight(to_tsvector('simple', coalesce(workaround, '')), 'C')) STORED;
CREATE INDEX ix_ka_search ON knowledge_articles USING gin (search_vector);
