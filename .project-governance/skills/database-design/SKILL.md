---
name: database-design
description: Relational schema design and Flyway migration rules for PITSCC (normalization, naming, UUIDs, constraints, indexes, audit, paired PostgreSQL/Oracle migrations).
---

# Skill: database-design

## Purpose
Keep the schema normalized, portable, auditable and versioned exactly as specified in
`architecture/DATABASE_ARCHITECTURE.md`.

## When to use
Any task touching `backend/src/main/resources/db/**`, JPA mappings of entities, repository queries,
transaction boundaries or audit columns.

## Required knowledge
3NF normalization, PostgreSQL and Oracle DDL differences, Flyway versioning, JPA/Hibernate 6
mappings, indexing and locking basics.

## Technical standards
- Table/column naming per DATABASE_ARCHITECTURE.md §2; identifiers ≤ 30 characters; no reserved words.
- PK `id` UUID (`uuid` / `RAW(16)`), app-generated (ADR-004).
- Every FK has an index; every enum column has a check constraint; required business fields `NOT NULL`.
- History tables append-only; no `ON DELETE CASCADE` on history, resolution or audit tables.
- Instants as `timestamptz` / `TIMESTAMP WITH TIME ZONE`; durations as seconds (`bigint` / `NUMBER(19)`).

## Project conventions
- Migration files: `V<n>__<verb>_<subject>.sql` (e.g. `V3__create_ticket_tables.sql`), same `<n>` and description in `postgresql/` and `oracle/`.
- One migration per task concern; released migrations are never edited.
- Demo data only in `db/demo/` loaded by the `demo` profile.

## Allowed operations
Create new migration versions in both vendor folders; add JPA mappings matching the schema;
add repository methods; add Testcontainers migration tests.

## Prohibited operations
- Editing an existing migration after it has been part of a completed task.
- Creating a migration for one vendor only.
- `flyway clean`, `DROP` of tables containing business data, data-destroying `DELETE` in migrations.
- JSON/array columns for business data; DB-specific features outside vendor folders.
- Hardcoded SLA durations or company data in migrations.

## Implementation guidelines
1. Model change in DATABASE_ARCHITECTURE.md first if it is new (via GOV task if it changes the architecture).
2. Write PostgreSQL migration, then Oracle equivalent (type table in §1).
3. Name every constraint explicitly.
4. Add/adjust JPA mapping; keep `ddl-auto=validate` passing.
5. Run migration ITs on PostgreSQL; run `-Poracle-it` when the task's plan requires Oracle evidence.

## Testing requirements
Flyway migration test (empty DB → latest) per vendor; constraint tests (unique, check, FK);
`ddl-auto=validate` context test.

## Validation checklist
- [ ] Paired migrations exist with identical version/description
- [ ] Names follow conventions and ≤ 30 chars
- [ ] FKs indexed, enums checked, NOT NULL correct
- [ ] Append-only tables have no update path
- [ ] Migration ITs green (PG; Oracle when required), outputs recorded

## Related plans
PLAN-002, 004, 007, 009, 011, 013, 016, 019.

## Related tasks
TASK-004–007, 013, 019, 020, 028, 033, 037, 043, 049.
