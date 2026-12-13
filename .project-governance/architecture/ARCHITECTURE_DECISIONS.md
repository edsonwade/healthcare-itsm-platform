# Architecture Decision Records

Format per decision: ID · Status · Context · Decision · Alternatives considered · Consequences.
Statuses: `Proposed`, `Accepted`, `Superseded by ADR-NNN`. New dependencies are allowed only
when listed in an Accepted ADR.

---
## ADR-001 Modular monolith
- **Status**: Accepted
- **Context**: Single user, single deployment, many related modules (tickets, SLA, analytics). Requirement explicitly asks for a modular monolith.
- **Decision**: One Spring Boot application with business modules as top-level packages and enforced boundaries.
- **Alternatives**: Microservices (operational overhead, no benefit for one user); layered monolith without modules (erodes boundaries).
- **Consequences**: Simple deployment and transactions; boundaries must be enforced by tests (ADR-014).

## ADR-002 Clean Architecture layering per module, pragmatic JPA in domain
- **Status**: Accepted
- **Context**: Clean Architecture requested; duplicating domain and JPA models doubles code for little gain.
- **Decision**: Layers `api → application → domain ← infrastructure`. Domain entities may carry Jakarta Persistence and Validation annotations; Spring Data repository interfaces live in `domain`. No Spring Web/Security in domain.
- **Alternatives**: Pure domain + separate persistence model with mappers; classic controller-service-repository without layering.
- **Consequences**: Less mapping code; domain stays testable without Spring; vendor-specific code isolated in `infrastructure`.

## ADR-003 PostgreSQL primary, Oracle compatibility through portable JPA + vendor adapters
- **Status**: Accepted
- **Context**: PostgreSQL recommended; Oracle must remain possible.
- **Decision**: Portable type mapping (DATABASE_ARCHITECTURE.md §1); native SQL only in `infrastructure` adapters with one implementation per vendor selected by Spring profile.
- **Alternatives**: jOOQ (extra dependency, licensing for Oracle); PostgreSQL only (violates requirement).
- **Consequences**: Every migration and native query written twice; Oracle integration tests required before a phase closes.

## ADR-004 Application-generated time-ordered UUID primary keys
- **Status**: Accepted
- **Context**: UUID PKs required; random UUIDv4 fragments B-tree indexes.
- **Decision**: Generate UUIDv7 in `shared.id.UuidGenerator` (small in-house implementation, no new dependency); `uuid` on PG, `RAW(16)` on Oracle.
- **Alternatives**: DB-generated UUIDs (vendor-specific); Hibernate `@UuidGenerator(style = TIME)` (acceptable fallback).
- **Consequences**: IDs known before insert; portable; ordered inserts.

## ADR-005 Flyway with common + vendor-specific locations
- **Status**: Accepted
- **Context**: DDL differs between PG and Oracle.
- **Decision**: `db/migration/common` + `db/migration/{vendor}`; identical version numbers per vendor; `ddl-auto=validate`.
- **Alternatives**: Liquibase with abstract changelogs (extra learning, still needs vendor SQL for FTS).
- **Consequences**: Strict pairing discipline, checked in the database-design skill checklist.

## ADR-006 Server-Sent Events for real-time updates
- **Status**: Accepted
- **Context**: Kanban and SLA countdowns need push updates; traffic is server → client; client actions already go through REST.
- **Decision**: SSE via Spring MVC `SseEmitter` at `/api/v1/stream`; client countdown ticks locally.
- **Alternatives**: WebSocket/STOMP (bidirectional not needed, more infrastructure); polling only (latency, load).
- **Consequences**: Simple, proxy-friendly (buffering disabled in nginx); one connection per tab; WebSocket can be added later via a new ADR if bidirectional needs appear.

## ADR-007 No EasyVista integration
- **Status**: Accepted (permanent)
- **Context**: EasyVista is the official ITSM; this app is a personal workspace.
- **Decision**: No API client, sync, webhook, DB link, credential or URL for EasyVista. Data enters manually, by copy/paste or CSV/Excel import.
- **Alternatives**: Read-only API sync (explicitly forbidden).
- **Consequences**: App works offline from EasyVista; users update statuses manually; import validation is important.

## ADR-008 Session-cookie authentication with CSRF protection
- **Status**: Accepted
- **Context**: Same-origin SPA served by the same proxy; single user.
- **Decision**: Spring Security server-side sessions, HttpOnly Secure SameSite=Lax cookie, `CookieCsrfTokenRepository` for SPA.
- **Alternatives**: JWT in local storage (XSS exposure, revocation complexity); OAuth2/OIDC (no IdP required for personal use).
- **Consequences**: Simple and secure; SSE works with cookie auth; horizontal scaling not needed.

## ADR-009 SLA engine as pure domain code with injected Clock
- **Status**: Accepted
- **Context**: SLA rules (business calendars, pauses, thresholds) are the most error-prone logic.
- **Decision**: `BusinessTimeCalculator`, `SlaDeadlineCalculator`, `SlaStateEvaluator` are framework-free classes taking `Clock`, calendar and policy value objects; persistence stores results (`sla_tracking`).
- **Alternatives**: Compute in SQL (non-portable, hard to test); third-party rules engine (unnecessary dependency).
- **Consequences**: Exhaustive unit tests possible; scheduler only orchestrates.

## ADR-010 Full-text search behind a SearchPort
- **Status**: Accepted
- **Context**: Multi-keyword search across tickets, investigations, resolutions, knowledge; similar ticket detection.
- **Decision**: `SearchPort` with PostgreSQL adapter (`tsvector` + GIN, `pg_trgm` similarity) and Oracle adapter (Oracle Text CONTEXT, `CONTAINS`/`FUZZY`). Similarity = weighted text rank + same category + shared tags.
- **Alternatives**: Elasticsearch/OpenSearch (extra infrastructure); Hibernate Search + Lucene (extra dependency, index files to back up).
- **Consequences**: No extra servers; two adapters to maintain; `pg_trgm` extension created by migration.

## ADR-011 Frontend tooling additions
- **Status**: Accepted
- **Context**: The stack lists React, TS, Tailwind, shadcn/ui, TanStack Table, Recharts, React Query. Build tool, routing, forms and drag-and-drop are needed.
- **Decision**: Vite, React Router, React Hook Form + Zod, dnd-kit, lucide-react (shadcn default icons), Vitest + React Testing Library + MSW, Playwright, ESLint + Prettier.
- **Alternatives**: Next.js (SSR not needed); Formik/Yup; react-beautiful-dnd (unmaintained).
- **Consequences**: These are the only approved frontend dependencies beyond the stated stack.

## ADR-012 Attachments on filesystem; Apache POI and Commons CSV for import/export
- **Status**: Accepted
- **Context**: Attachments and Excel/CSV import/export required.
- **Decision**: Binary files on a mounted volume with metadata in DB; Apache POI (streaming `XSSF`/`SXSSF`) for Excel; Apache Commons CSV for CSV.
- **Alternatives**: BLOB storage (DB bloat, Oracle/PG differences); object storage (extra infrastructure).
- **Consequences**: Backups include the volume; strict path handling (SECURITY_ARCHITECTURE.md §6).

## ADR-013 Testcontainers for database integration tests
- **Status**: Accepted
- **Context**: Must prove PG and Oracle compatibility and real Flyway migrations.
- **Decision**: Testcontainers PostgreSQL in every integration run; Oracle Free container in a Maven profile `-Poracle-it` run before closing database-affecting phases.
- **Alternatives**: H2 (hides vendor differences).
- **Consequences**: Docker required for integration tests; Oracle tests slower, run per phase.

## ADR-014 ArchUnit for architecture rules
- **Status**: Accepted
- **Context**: Module and layer boundaries must not erode.
- **Decision**: ArchUnit (test scope) tests for layer rules, module dependency allow-list and "no EasyVista" naming/package rule.
- **Alternatives**: Spring Modulith (heavier conventions); manual review only.
- **Consequences**: Boundary violations fail the build.

## ADR-015 Supporting tables beyond the required list
- **Status**: Accepted
- **Context**: Required table list lacks storage for users, calendar details, article↔ticket links, score weights and import jobs.
- **Decision**: Add `app_users`, `sla_calendar_working_hours`, `sla_calendar_holidays`, `knowledge_article_tickets`, `performance_score_config`, `import_jobs`, `import_job_rows`.
- **Alternatives**: JSON columns (non-portable, unqueryable).
- **Consequences**: Fully normalized model; all required tables still exist with their specified names.

## ADR-016 Explainable, configurable performance score
- **Status**: Accepted
- **Context**: Score must reflect SLA deterioration/improvement without arbitrary values.
- **Decision**: Weighted sum of normalized components with weights stored in `performance_score_config` (sum = 1.0) and a per-component breakdown in the API/UI; snapshots stored weekly and monthly in `performance_snapshots`.
- **Alternatives**: Fixed formula in code; ML-based scoring (opaque).
- **Consequences**: Trends are reproducible; changing weights creates a new config version and does not rewrite past snapshots.

## ADR-017 Single-agent governance enforced by project-local hooks
- **Status**: Accepted
- **Context**: Development is done by an AI agent; risks are scope creep, Git usage, destructive commands and edits outside the project.
- **Decision**: One agent identity `PRIMARY_PROJECT_ENGINEER`, one active task, task-to-skill mapping, and Claude Code project hooks (`.claude/settings.json` → `.project-governance/hooks/scripts/*.ps1`) that read `.project-governance/configuration/settings.json`.
- **Alternatives**: Instructions only (unenforced); global user hooks (forbidden: user-level configuration).
- **Consequences**: Enforcement only in Claude Code sessions opened in this folder; hooks require PowerShell 7 (`pwsh`); other tools rely on AGENTS.md.
