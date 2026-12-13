-- V7 full-text search (ADR-010, DATABASE_ARCHITECTURE.md §6) for PostgreSQL.
-- Paired with db/migration/oracle/V7__create_full_text_indexes.sql (Oracle Text CONTEXT indexes).
-- Generated tsvector columns + GIN indexes, text configuration 'simple' (multilingual ticket
-- text, postgresql skill). Queried with websearch_to_tsquery('simple', :q) in the search adapter.

-- Similarity on reference and subject (pg_trgm is a trusted extension: no superuser needed).
CREATE EXTENSION IF NOT EXISTS pg_trgm;

ALTER TABLE tickets ADD COLUMN search_vector tsvector GENERATED ALWAYS AS (
    setweight(to_tsvector('simple', coalesce(easyvista_reference, '')), 'A')
    || setweight(to_tsvector('simple', coalesce(subject, '')), 'A')
    || setweight(to_tsvector('simple', coalesce(description, '')), 'B')
    || setweight(to_tsvector('simple', coalesce(error_message, '')), 'B')) STORED;
CREATE INDEX ix_tickets_search ON tickets USING gin (search_vector);
CREATE INDEX ix_tickets_ev_ref_trgm ON tickets USING gin (easyvista_reference gin_trgm_ops);
CREATE INDEX ix_tickets_subject_trgm ON tickets USING gin (subject gin_trgm_ops);

ALTER TABLE ticket_investigations ADD COLUMN search_vector tsvector GENERATED ALWAYS AS (
    setweight(to_tsvector('simple', coalesce(title, '')), 'A')
    || setweight(to_tsvector('simple', coalesce(root_cause, '')), 'A')
    || setweight(to_tsvector('simple', coalesce(findings, '')), 'B')
    || setweight(to_tsvector('simple', coalesce(symptoms, '')), 'B')
    || setweight(to_tsvector('simple', coalesce(notes, '')), 'C')
    || setweight(to_tsvector('simple', coalesce(actions_taken, '')), 'C')) STORED;
CREATE INDEX ix_investigations_search ON ticket_investigations USING gin (search_vector);

ALTER TABLE ticket_resolutions ADD COLUMN search_vector tsvector GENERATED ALWAYS AS (
    setweight(to_tsvector('simple', coalesce(summary, '')), 'A')
    || setweight(to_tsvector('simple', coalesce(root_cause, '')), 'A')
    || setweight(to_tsvector('simple', coalesce(solution, '')), 'B')) STORED;
CREATE INDEX ix_resolutions_search ON ticket_resolutions USING gin (search_vector);

ALTER TABLE knowledge_articles ADD COLUMN search_vector tsvector GENERATED ALWAYS AS (
    setweight(to_tsvector('simple', coalesce(title, '')), 'A')
    || setweight(to_tsvector('simple', coalesce(summary, '')), 'A')
    || setweight(to_tsvector('simple', coalesce(problem, '')), 'B')
    || setweight(to_tsvector('simple', coalesce(root_cause, '')), 'B')
    || setweight(to_tsvector('simple', coalesce(solution, '')), 'B')
    || setweight(to_tsvector('simple', coalesce(workaround, '')), 'C')) STORED;
CREATE INDEX ix_ka_search ON knowledge_articles USING gin (search_vector);
