---
name: oracle
description: Oracle 19c+/23ai compatibility for PITSCC (portable DDL, RAW(16) UUIDs, Oracle Text search, function-based indexes, Oracle Testcontainers profile).
---

# Skill: oracle

## Purpose
Guarantee the application runs on Oracle without code changes outside vendor adapters (ADR-003).

## When to use
Tasks with files in `db/migration/oracle/**`, Oracle adapters, or the Oracle compatibility run.

## Required knowledge
Oracle data types, identifier rules, sequences vs app IDs, Oracle Text (`CONTEXT` index,
`CONTAINS`, `SCORE`, `FUZZY`), function-based indexes, Hibernate `OracleDialect`, Testcontainers
`OracleContainer` (`gvenzl/oracle-free`).

## Technical standards
- Types: `RAW(16)` UUID, `VARCHAR2(n CHAR)`, `CLOB`, `TIMESTAMP WITH TIME ZONE`, `DATE`, `NUMBER(1)` + check for booleans, `NUMBER(19)` for seconds.
- Empty string equals NULL in Oracle: domain must not rely on `''` vs `NULL` distinction; required text validated as non-blank.
- Identifiers ≤ 30 chars, unquoted, upper-case semantics.
- One open cycle: `CREATE UNIQUE INDEX ux_cycles_open ON ticket_resolution_cycles (CASE WHEN closed_at IS NULL THEN ticket_id END)`.
- Full-text: `CREATE INDEX ... INDEXTYPE IS CTXSYS.CONTEXT PARAMETERS ('SYNC (ON COMMIT)')`; multi-column via `MULTI_COLUMN_DATASTORE` preference created in the migration.
- Pagination with `OFFSET ... FETCH` (Hibernate handles it for JPQL).

## Project conventions
Native SQL only in `*OracleAdapter` classes, profile `oracle`; Oracle ITs run with Maven profile
`-Poracle-it`; image pinned.

## Allowed operations
Create Oracle migrations paired with PG; Oracle adapters; Oracle ITs.

## Prohibited operations
Connecting to any non-local Oracle; PL/SQL business logic; `CONNECT BY` in shared code; DBA-level
grants beyond CTXAPP for Oracle Text; skipping Oracle evidence where the plan requires it.

## Implementation guidelines
1. Translate PG migration using the type table. 2. Replace partial indexes with function-based ones.
3. Implement Oracle search adapter with `CONTAINS(..., :q, 1) > 0 ORDER BY SCORE(1) DESC`.
4. Run `-Poracle-it` and record results.

## Testing requirements
Same migration and adapter tests as PostgreSQL, executed against Oracle Free container.

## Validation checklist
- [ ] Every PG migration has an Oracle twin
- [ ] Empty-string semantics handled
- [ ] Oracle ITs green, output recorded

## Related plans
PLAN-002, 013, 014, 015, 018.

## Related tasks
TASK-004–007, 037, 039, 041, 048.
