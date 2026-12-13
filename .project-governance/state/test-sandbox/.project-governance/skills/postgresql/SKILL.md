---
name: postgresql
description: PostgreSQL 16 specifics for PITSCC (DDL, full-text search with tsvector/GIN, pg_trgm similarity, partial indexes, Testcontainers).
---

# Skill: postgresql

## Purpose
Implement and verify PostgreSQL-specific schema and queries for the primary database.

## When to use
Tasks with files in `db/migration/postgresql/**`, PostgreSQL search/similarity adapters, or PG
integration tests.

## Required knowledge
PostgreSQL 16 types, constraints, `tsvector`/`tsquery`, `websearch_to_tsquery`, GIN indexes,
`pg_trgm`, partial unique indexes, `EXPLAIN ANALYZE`, Testcontainers `PostgreSQLContainer`.

## Technical standards
- Types: `uuid`, `varchar(n)`, `text`, `timestamptz`, `date`, `boolean`, `bigint`, `numeric(p,s)`.
- Full-text: generated column `search_vector tsvector GENERATED ALWAYS AS (setweight(to_tsvector('simple', coalesce(subject,'')),'A') || ...) STORED` + GIN index. Language config `simple` by default (multilingual ticket text; configurable later via ADR).
- Query with `websearch_to_tsquery('simple', :q)` and `ts_rank_cd`; multi-keyword AND semantics.
- Similarity: `CREATE EXTENSION IF NOT EXISTS pg_trgm` in a migration; GIN `gin_trgm_ops` on `subject`, `easyvista_reference`.
- One open resolution cycle: `CREATE UNIQUE INDEX ux_cycles_open ON ticket_resolution_cycles(ticket_id) WHERE closed_at IS NULL`.

## Project conventions
Native SQL only in `*PostgresAdapter` classes in `infrastructure`, active with profile `postgres`.
Bind parameters only. Container image pinned (`postgres:16-alpine`).

## Allowed operations
Create PG migrations (paired with Oracle), PG adapters, PG ITs; run them via `./mvnw verify`.

## Prohibited operations
Superuser-only features beyond `pg_trgm`; `SERIAL`/`IDENTITY` for PKs; JSONB business data;
connecting to any database other than local containers/compose; dropping data.

## Implementation guidelines
1. Write DDL with explicit constraint names. 2. Add FTS/trigram indexes where search applies.
3. Check plans with `EXPLAIN ANALYZE` on the 50k fixture for search tasks and record timing.

## Testing requirements
Testcontainers PG for every adapter; search relevance tests with fixtures; performance timing for PLAN-014.

## Validation checklist
- [ ] Migration paired with Oracle version
- [ ] Indexes used (EXPLAIN evidence for search tasks)
- [ ] ITs green, outputs recorded

## Related plans
PLAN-002, 013, 014, 015.

## Related tasks
TASK-004–007, 037, 039, 041.
