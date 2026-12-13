# Task Registry

Single register of all implementation tasks. A task may be executed only when:
1. the owner explicitly authorizes it,
2. its `dependencies` are `completed`,
3. it lists at least one skill that exists in `.project-governance/skills/`,
4. it is copied into `.project-governance/state/active-task.json` (see `agents/TASK_EXECUTION_RULES.md`).

Status values: `pending` · `in_progress` · `blocked` · `completed`. Only one task may be
`in_progress` at any time.

**Default prohibited paths for every task** (enforced by the pre-execution hook from
`configuration/settings.json → protected_paths`): `.git/**`, `.project-governance/**` (except
`state/` and the registry status line of the active task), `.claude/**`, `AGENTS.md`, `CLAUDE.md`,
`Doc/**`, `.gitignore`, `LICENSE`. Every task also forbids: Git commands, deletions,
EasyVista connectivity, unapproved dependencies (not in an Accepted ADR), unrelated refactoring.

Path globs: `**` = any depth, `*` = one segment.

---

## PLAN-001 — Project foundation and infrastructure

```yaml
plan_id: PLAN-001
task_id: TASK-001
title: Create backend Maven skeleton
skills: [java-springboot, security]
objective: Runnable Spring Boot 3 / Java 21 application with health endpoint and profiles.
scope: [backend/pom.xml, Maven wrapper, CommandCenterApplication, application*.yml, /api/v1/health via actuator, context-load test]
dependencies: []
allowed_paths: ["backend/**"]
prohibited_paths: ["frontend/**", "infrastructure/**", "backend/src/main/resources/db/**"]
acceptance_criteria:
  - "./mvnw verify passes on Java 21"
  - "No business code, no migrations"
  - "No secrets in application*.yml (env placeholders only)"
validation: ["./mvnw verify output recorded", "secret scan clean"]
status: completed
```

```yaml
plan_id: PLAN-001
task_id: TASK-002
title: Create frontend Vite + React + TS skeleton with Tailwind and shadcn/ui setup
skills: [react-typescript, enterprise-ui-ux]
objective: Building, linting and testing frontend shell with a placeholder page.
scope: [package.json with ADR-011 dependencies only, tsconfig strict, tailwind, shadcn components.json, ESLint/Prettier, Vitest setup]
dependencies: []
allowed_paths: ["frontend/**"]
prohibited_paths: ["backend/**", "infrastructure/**"]
acceptance_criteria:
  - "npm run build, npm run lint, npm run test pass"
  - "package-lock.json committed-ready, no global installs"
validation: ["build/lint/test outputs recorded"]
status: pending
```

```yaml
plan_id: PLAN-001
task_id: TASK-003
title: Docker and Compose infrastructure with PostgreSQL and nginx
skills: [project-documentation, security]
objective: docker compose up runs proxy + backend + postgres locally.
scope: [infrastructure/docker/backend.Dockerfile, frontend.Dockerfile, nginx.conf (SSE buffering off), docker-compose.yml, .env.example, README Installation section]
dependencies: [TASK-001, TASK-002]
allowed_paths: ["infrastructure/**", ".env.example", "README.md"]
prohibited_paths: ["backend/src/**", "frontend/src/**"]
acceptance_criteria:
  - "Health endpoint reachable through proxy"
  - "Containers run as non-root"
  - ".env.example has no real values"
validation: ["docker compose config valid", "smoke check output recorded"]
status: pending
```

## PLAN-002 — Database architecture and migrations

```yaml
plan_id: PLAN-002
task_id: TASK-004
title: Identity, catalog and priority tables (PG + Oracle)
skills: [database-design, postgresql, oracle]
objective: Migrations V1-V2 for app_users, analysts, ticket_categories, tags, ticket_priorities.
scope: [db/migration/postgresql/V1__*.sql, V2__*.sql, db/migration/oracle/V1__*.sql, V2__*.sql]
dependencies: [TASK-001]
allowed_paths: ["backend/src/main/resources/db/migration/**", "backend/src/test/**", "backend/pom.xml"]
prohibited_paths: ["backend/src/main/java/**", "frontend/**"]
acceptance_criteria:
  - "Naming and type rules of DATABASE_ARCHITECTURE.md respected"
  - "Both vendors migrate clean schema"
validation: ["Flyway IT PostgreSQL", "Flyway IT Oracle (-Poracle-it)"]
status: pending
```

```yaml
plan_id: PLAN-002
task_id: TASK-005
title: Ticket core tables
skills: [database-design, postgresql, oracle]
objective: tickets, ticket_tags, ticket_status_history, ticket_comments, ticket_attachments, favorites.
scope: [V3 migrations both vendors, constraint tests]
dependencies: [TASK-004]
allowed_paths: ["backend/src/main/resources/db/migration/**", "backend/src/test/**"]
prohibited_paths: ["backend/src/main/java/**", "frontend/**"]
acceptance_criteria: ["Unique EasyVista reference", "status/priority check constraints", "FK indexes"]
validation: ["Flyway ITs both vendors", "constraint violation tests"]
status: pending
```

```yaml
plan_id: PLAN-002
task_id: TASK-006
title: Investigation, resolution and SLA tables
skills: [database-design, postgresql, oracle, sla-engine]
objective: ticket_investigations, ticket_investigation_sessions, ticket_time_entries, ticket_resolution_cycles, ticket_resolutions, sla_policies, sla_calendars, sla_calendar_working_hours, sla_calendar_holidays, sla_tracking.
scope: [V4-V5 migrations both vendors]
dependencies: [TASK-005]
allowed_paths: ["backend/src/main/resources/db/migration/**", "backend/src/test/**"]
prohibited_paths: ["backend/src/main/java/**", "frontend/**"]
acceptance_criteria: ["One open cycle per ticket (partial/function index)", "SLA percentage checks", "no SLA seed values"]
validation: ["Flyway ITs both vendors", "open-cycle uniqueness test"]
status: pending
```

```yaml
plan_id: PLAN-002
task_id: TASK-007
title: Knowledge, analytics, import, audit tables and full-text indexes
skills: [database-design, postgresql, oracle]
objective: knowledge_articles, knowledge_article_tags, knowledge_article_tickets, performance_metrics, performance_snapshots, performance_score_config, import_jobs, import_job_rows, audit_logs, FTS indexes.
scope: [V6-V7 migrations both vendors, pg_trgm extension, Oracle Text indexes]
dependencies: [TASK-006]
allowed_paths: ["backend/src/main/resources/db/migration/**", "backend/src/test/**"]
prohibited_paths: ["backend/src/main/java/**", "frontend/**"]
acceptance_criteria: ["All required tables of Doc §4 exist", "FTS indexes created on both vendors"]
validation: ["Flyway ITs both vendors", "table inventory test"]
status: pending
```

## PLAN-003 — Backend foundation

```yaml
plan_id: PLAN-003
task_id: TASK-008
title: Shared kernel (UUIDv7, Clock, base entity, auditing, pagination)
skills: [java-springboot, testing-quality]
objective: Reusable kernel used by all modules.
scope: [shared/id, shared/time, shared/persistence, shared/web/PageResponse, config/JpaConfig]
dependencies: [TASK-007]
allowed_paths: ["backend/src/main/java/com/itsupport/commandcenter/shared/**", "backend/src/main/java/com/itsupport/commandcenter/config/**", "backend/src/test/**"]
prohibited_paths: ["frontend/**", "backend/src/main/resources/db/**"]
acceptance_criteria: ["UUIDv7 monotonic tests", "auditing fills created/updated fields"]
validation: ["./mvnw verify"]
status: pending
```

```yaml
plan_id: PLAN-003
task_id: TASK-009
title: Global exception handling and OpenAPI
skills: [java-springboot, testing-quality]
objective: RFC 9457 ProblemDetail for all errors; Springdoc at /api/docs.
scope: [shared/error, config/OpenApiConfig]
dependencies: [TASK-008]
allowed_paths: ["backend/src/main/java/com/itsupport/commandcenter/shared/**", "backend/src/main/java/com/itsupport/commandcenter/config/**", "backend/src/test/**", "backend/src/main/resources/application*.yml"]
prohibited_paths: ["frontend/**", "backend/src/main/resources/db/**"]
acceptance_criteria: ["400/404/409/422/500 mapped", "no stack traces in responses"]
validation: ["WebMvc tests", "./mvnw verify"]
status: pending
```

```yaml
plan_id: PLAN-003
task_id: TASK-010
title: Architecture tests (ArchUnit)
skills: [java-springboot, testing-quality]
objective: Enforce layer rules, module allow-list and no-EasyVista rule.
scope: [backend/src/test/java/.../architecture]
dependencies: [TASK-009]
allowed_paths: ["backend/src/test/**", "backend/pom.xml"]
prohibited_paths: ["backend/src/main/**", "frontend/**"]
acceptance_criteria: ["Rules from BACKEND_ARCHITECTURE.md §2 encoded", "build fails on violation (proved by a temporary failing fixture in test sources only)"]
validation: ["./mvnw verify"]
status: pending
```

## PLAN-004 — Authentication and security

```yaml
plan_id: PLAN-004
task_id: TASK-011
title: Identity module and password storage
skills: [security, java-springboot]
objective: app_users/analysts entities, Argon2id encoder, owner bootstrap from env vars, password policy.
scope: [identity module]
dependencies: [TASK-010]
allowed_paths: ["backend/src/main/java/com/itsupport/commandcenter/identity/**", "backend/src/main/java/com/itsupport/commandcenter/config/**", "backend/src/test/**", "backend/pom.xml"]
prohibited_paths: ["frontend/**", "backend/src/main/resources/db/**"]
acceptance_criteria: ["No default password in code", "forced password change flag"]
validation: ["unit + IT tests", "secret scan"]
status: pending
```

```yaml
plan_id: PLAN-004
task_id: TASK-012
title: Security filter chain, session, CSRF, roles, lockout
skills: [security, java-springboot, testing-quality]
objective: Auth endpoints and authorization matrix.
scope: [config/security, identity/api]
dependencies: [TASK-011]
allowed_paths: ["backend/src/main/java/com/itsupport/commandcenter/identity/**", "backend/src/main/java/com/itsupport/commandcenter/config/**", "backend/src/test/**"]
prohibited_paths: ["frontend/**", "backend/src/main/resources/db/**"]
acceptance_criteria: ["401/403 matrix", "CSRF required on mutations", "5-attempt lockout"]
validation: ["security test suite"]
status: pending
```

```yaml
plan_id: PLAN-004
task_id: TASK-013
title: Audit module
skills: [security, java-springboot, database-design]
objective: Append-only audit_logs written from events and security events.
scope: [audit module]
dependencies: [TASK-012]
allowed_paths: ["backend/src/main/java/com/itsupport/commandcenter/audit/**", "backend/src/test/**"]
prohibited_paths: ["frontend/**", "backend/src/main/resources/db/**"]
acceptance_criteria: ["login success/failure audited", "no secrets in audit summary"]
validation: ["IT tests"]
status: pending
```

## PLAN-005 — Frontend foundation and design system

```yaml
plan_id: PLAN-005
task_id: TASK-014
title: Design tokens and common components
skills: [enterprise-ui-ux, react-typescript]
objective: Tokens (priority, SLA states, themes), PriorityBadge, StatusBadge, SlaStateBadge, EmptyState, ErrorState, LoadingSkeleton, PageHeader, DataTable.
scope: [frontend/src/components/**, frontend/src/styles/**]
dependencies: [TASK-002]
allowed_paths: ["frontend/src/components/**", "frontend/src/styles/**", "frontend/src/test/**", "frontend/tailwind.config.ts"]
prohibited_paths: ["backend/**"]
acceptance_criteria: ["color never sole indicator", "axe: no violations in component tests"]
validation: ["npm run test", "npm run lint", "tsc --noEmit"]
status: pending
```

```yaml
plan_id: PLAN-005
task_id: TASK-015
title: App shell, routing, API client, SSE client
skills: [react-typescript, enterprise-ui-ux]
objective: Layout, lazy routes, http wrapper with ProblemDetail, query client, EventSource hook.
scope: [frontend/src/app/**, frontend/src/lib/**, frontend/src/hooks/**]
dependencies: [TASK-014]
allowed_paths: ["frontend/src/app/**", "frontend/src/lib/**", "frontend/src/hooks/**", "frontend/src/test/**", "frontend/src/main.tsx", "frontend/src/App.tsx"]
prohibited_paths: ["backend/**"]
acceptance_criteria: ["CSRF header on mutations", "errors parsed to ApiError"]
validation: ["unit tests", "lint", "type-check"]
status: pending
```

```yaml
plan_id: PLAN-005
task_id: TASK-016
title: Auth feature (login, logout, guard)
skills: [react-typescript, security, enterprise-ui-ux]
objective: Login page and RequireAuth guard against backend auth endpoints.
scope: [frontend/src/features/auth/**]
dependencies: [TASK-015, TASK-012]
allowed_paths: ["frontend/src/features/auth/**", "frontend/src/app/**", "frontend/src/test/**"]
prohibited_paths: ["backend/**"]
acceptance_criteria: ["401 redirects to login preserving return URL", "no token stored in localStorage"]
validation: ["RTL + MSW tests"]
status: pending
```

## PLAN-007 — Ticket management (executed before PLAN-006, see roadmap)

```yaml
plan_id: PLAN-007
task_id: TASK-019
title: Catalog module (categories, subcategories, tags, priorities)
skills: [java-springboot, database-design]
objective: CRUD for catalog data, priorities read-only codes P1-P5.
scope: [catalog module]
dependencies: [TASK-013]
allowed_paths: ["backend/src/main/java/com/itsupport/commandcenter/catalog/**", "backend/src/test/**"]
prohibited_paths: ["frontend/**", "backend/src/main/resources/db/**"]
acceptance_criteria: ["subcategory must belong to category", "OWNER-only writes"]
validation: ["unit + API ITs"]
status: pending
```

```yaml
plan_id: PLAN-007
task_id: TASK-020
title: Ticket domain, lifecycle and status history
skills: [java-springboot, database-design, testing-quality]
objective: Ticket aggregate, TicketLifecycle, changeStatus with history.
scope: [ticket/domain, ticket/application]
dependencies: [TASK-019]
allowed_paths: ["backend/src/main/java/com/itsupport/commandcenter/ticket/**", "backend/src/test/**"]
prohibited_paths: ["frontend/**", "backend/src/main/resources/db/**"]
acceptance_criteria: ["every allowed and forbidden transition tested", "history row per transition"]
validation: ["./mvnw verify"]
status: pending
```

```yaml
plan_id: PLAN-007
task_id: TASK-021
title: Ticket REST API (CRUD, quick registration, transitions, comments, favorites)
skills: [java-springboot, security, testing-quality]
objective: Endpoints from BACKEND_ARCHITECTURE.md §5 for tickets.
scope: [ticket/api]
dependencies: [TASK-020]
allowed_paths: ["backend/src/main/java/com/itsupport/commandcenter/ticket/**", "backend/src/test/**"]
prohibited_paths: ["frontend/**", "backend/src/main/resources/db/**"]
acceptance_criteria: ["quick registration with 4 fields", "409 on optimistic lock", "archive instead of delete"]
validation: ["API ITs with Testcontainers"]
status: pending
```

```yaml
plan_id: PLAN-007
task_id: TASK-022
title: Secure attachments
skills: [security, java-springboot]
objective: Upload/download with size/type allow-list, magic bytes, path containment, checksum.
scope: [ticket attachments, AttachmentStoragePort filesystem adapter]
dependencies: [TASK-021]
allowed_paths: ["backend/src/main/java/com/itsupport/commandcenter/ticket/**", "backend/src/test/**", "backend/src/main/resources/application*.yml"]
prohibited_paths: ["frontend/**", "backend/src/main/resources/db/**"]
acceptance_criteria: ["traversal names rejected", "oversize → 413", "download forces attachment disposition"]
validation: ["security tests"]
status: pending
```

```yaml
plan_id: PLAN-007
task_id: TASK-023
title: Ticket screens (list, detail, quick register, form)
skills: [react-typescript, enterprise-ui-ux]
objective: Ticket UI with TanStack Table and detail tabs.
scope: [frontend/src/features/tickets/**]
dependencies: [TASK-021, TASK-016]
allowed_paths: ["frontend/src/features/tickets/**", "frontend/src/app/routes.tsx", "frontend/src/test/**"]
prohibited_paths: ["backend/**"]
acceptance_criteria: ["loading/empty/error states", "server validation errors mapped to fields"]
validation: ["component tests", "lint", "type-check"]
status: pending
```

## PLAN-009 — SLA engine

```yaml
plan_id: PLAN-009
task_id: TASK-027
title: Business time calculator and calendars
skills: [sla-engine, java-springboot, testing-quality]
objective: BusinessTimeCalculator (addBusinessSeconds, businessSecondsBetween) and calendar domain.
scope: [sla/domain calendar classes]
dependencies: [TASK-020]
allowed_paths: ["backend/src/main/java/com/itsupport/commandcenter/sla/**", "backend/src/test/**"]
prohibited_paths: ["frontend/**", "backend/src/main/resources/db/**"]
acceptance_criteria: ["holidays, weekends, DST, multi-interval days covered", "property test inverse holds"]
validation: ["unit tests", "coverage ≥ 90% sla.domain"]
status: pending
```

```yaml
plan_id: PLAN-009
task_id: TASK-028
title: SLA policies, tracking, deadline and state evaluation
skills: [sla-engine, java-springboot, database-design, testing-quality]
objective: Policy versioning, SlaTracking per cycle, pause rule, SlaStateEvaluator.
scope: [sla module domain/application/infrastructure]
dependencies: [TASK-027]
allowed_paths: ["backend/src/main/java/com/itsupport/commandcenter/sla/**", "backend/src/main/java/com/itsupport/commandcenter/ticket/application/**", "backend/src/test/**"]
prohibited_paths: ["frontend/**", "backend/src/main/resources/db/**"]
acceptance_criteria: ["NOT_CONFIGURED when no policy", "every state of SLA_ARCHITECTURE.md §5 tested", "no hardcoded SLA durations"]
validation: ["unit + IT tests"]
status: pending
```

```yaml
plan_id: PLAN-009
task_id: TASK-029
title: SLA API, scheduler and SSE events
skills: [sla-engine, java-springboot]
objective: SLA config endpoints, GET /tickets/{id}/sla, evaluation scheduler emitting state changes.
scope: [sla/api, sla/infrastructure scheduler]
dependencies: [TASK-028, TASK-024]
allowed_paths: ["backend/src/main/java/com/itsupport/commandcenter/sla/**", "backend/src/test/**"]
prohibited_paths: ["frontend/**", "backend/src/main/resources/db/**"]
acceptance_criteria: ["events only on state change", "OWNER-only config writes"]
validation: ["API ITs", "scheduler IT with fixed Clock"]
status: pending
```

```yaml
plan_id: PLAN-009
task_id: TASK-030
title: SLA configuration screens and countdown component
skills: [sla-engine, react-typescript, enterprise-ui-ux]
objective: Policy and calendar settings UI, SlaCountdown (calendar and business modes).
scope: [frontend/src/features/sla/**, frontend/src/components/common/SlaCountdown*]
dependencies: [TASK-029, TASK-014]
allowed_paths: ["frontend/src/features/sla/**", "frontend/src/components/common/**", "frontend/src/lib/time/**", "frontend/src/test/**"]
prohibited_paths: ["backend/**"]
acceptance_criteria: ["countdown stops outside working hours in BUSINESS mode", "paused indicator"]
validation: ["fake-timer tests", "lint", "type-check"]
status: pending
```

## PLAN-008 — Kanban and real-time tracking

```yaml
plan_id: PLAN-008
task_id: TASK-024
title: Realtime module (SSE emitter registry)
skills: [java-springboot, security, testing-quality]
objective: /api/v1/stream with heartbeat, AFTER_COMMIT fan-out, authenticated.
scope: [realtime module]
dependencies: [TASK-021]
allowed_paths: ["backend/src/main/java/com/itsupport/commandcenter/realtime/**", "backend/src/test/**"]
prohibited_paths: ["frontend/**", "backend/src/main/resources/db/**"]
acceptance_criteria: ["unauthenticated stream → 401", "events after commit only"]
validation: ["IT tests"]
status: pending
```

```yaml
plan_id: PLAN-008
task_id: TASK-025
title: Kanban board UI with drag-and-drop
skills: [react-typescript, enterprise-ui-ux]
objective: Six columns, cards with priority/SLA/elapsed time, dnd-kit with keyboard sensor, filters, sorting, search.
scope: [frontend/src/features/kanban/**]
dependencies: [TASK-023, TASK-030]
allowed_paths: ["frontend/src/features/kanban/**", "frontend/src/app/routes.tsx", "frontend/src/test/**"]
prohibited_paths: ["backend/**"]
acceptance_criteria: ["optimistic move with rollback on 409", "reason dialog for Resolved/Reopened"]
validation: ["component tests", "lint", "type-check"]
status: pending
```

```yaml
plan_id: PLAN-008
task_id: TASK-026
title: Real-time sync and Kanban E2E
skills: [react-typescript, testing-quality]
objective: SSE-driven cache updates and Playwright two-tab test.
scope: [frontend/src/hooks/useServerEvents*, tests/e2e/kanban*]
dependencies: [TASK-025, TASK-024]
allowed_paths: ["frontend/src/hooks/**", "frontend/src/features/kanban/**", "tests/e2e/**"]
prohibited_paths: ["backend/**"]
acceptance_criteria: ["second tab reflects move within 2 s"]
validation: ["Playwright run output recorded"]
status: pending
```

## PLAN-010 — Investigation management

```yaml
plan_id: PLAN-010
task_id: TASK-031
title: Investigation module backend (records, sessions, time entries)
skills: [java-springboot, testing-quality]
objective: Investigations with Doc §3.5 fields, start/pause/stop sessions, ticket_time_entries per stage.
scope: [investigation module]
dependencies: [TASK-021]
allowed_paths: ["backend/src/main/java/com/itsupport/commandcenter/investigation/**", "backend/src/test/**"]
prohibited_paths: ["frontend/**", "backend/src/main/resources/db/**"]
acceptance_criteria: ["single running session per user", "time per stage recorded on each transition"]
validation: ["unit + API ITs"]
status: pending
```

```yaml
plan_id: PLAN-010
task_id: TASK-032
title: Investigation UI and session timer
skills: [react-typescript, enterprise-ui-ux]
objective: Investigation list/form and SessionTimer on ticket detail.
scope: [frontend/src/features/investigations/**]
dependencies: [TASK-031, TASK-023]
allowed_paths: ["frontend/src/features/investigations/**", "frontend/src/features/tickets/**", "frontend/src/test/**"]
prohibited_paths: ["backend/**"]
acceptance_criteria: ["elapsed vs active working time shown separately"]
validation: ["component tests"]
status: pending
```

## PLAN-011 — Resolution history

```yaml
plan_id: PLAN-011
task_id: TASK-033
title: Resolution cycles and immutable resolutions
skills: [java-springboot, database-design, sla-engine, testing-quality]
objective: ResolveTicket creates resolution in current cycle, stores durations and SLA outcome.
scope: [resolution module]
dependencies: [TASK-028, TASK-031]
allowed_paths: ["backend/src/main/java/com/itsupport/commandcenter/resolution/**", "backend/src/main/java/com/itsupport/commandcenter/ticket/application/**", "backend/src/test/**"]
prohibited_paths: ["frontend/**", "backend/src/main/resources/db/**"]
acceptance_criteria: ["no update/delete path for resolutions", "corrections create superseding row"]
validation: ["unit + IT tests"]
status: pending
```

```yaml
plan_id: PLAN-011
task_id: TASK-034
title: Resolution timeline UI and resolve dialog
skills: [react-typescript, enterprise-ui-ux]
objective: Timeline of cycles/resolutions on ticket detail.
scope: [frontend/src/features/resolutions/**]
dependencies: [TASK-033, TASK-023]
allowed_paths: ["frontend/src/features/resolutions/**", "frontend/src/features/tickets/**", "frontend/src/test/**"]
prohibited_paths: ["backend/**"]
acceptance_criteria: ["each cycle shows duration and SLA outcome"]
validation: ["component tests"]
status: pending
```

## PLAN-012 — Reopened ticket management

```yaml
plan_id: PLAN-012
task_id: TASK-035
title: Reopen use case and reopened query
skills: [java-springboot, sla-engine, testing-quality]
objective: ReopenTicket (mandatory reason) opens new cycle + SLA tracking; GET /tickets/reopened.
scope: [resolution module]
dependencies: [TASK-033]
allowed_paths: ["backend/src/main/java/com/itsupport/commandcenter/resolution/**", "backend/src/main/java/com/itsupport/commandcenter/sla/application/**", "backend/src/test/**"]
prohibited_paths: ["frontend/**", "backend/src/main/resources/db/**"]
acceptance_criteria: ["n reopenings preserved", "query returns all Doc §3.7 fields"]
validation: ["IT tests"]
status: pending
```

```yaml
plan_id: PLAN-012
task_id: TASK-036
title: Reopened tickets page
skills: [react-typescript, enterprise-ui-ux]
objective: Dedicated page with multi-reopen highlighting and previous SLA performance.
scope: [frontend/src/features/resolutions/pages/ReopenedTicketsPage*]
dependencies: [TASK-035, TASK-034]
allowed_paths: ["frontend/src/features/resolutions/**", "frontend/src/app/routes.tsx", "frontend/src/test/**"]
prohibited_paths: ["backend/**"]
acceptance_criteria: ["tickets reopened ≥ 2 visually highlighted with label"]
validation: ["component tests"]
status: pending
```

## PLAN-013 — Knowledge base

```yaml
plan_id: PLAN-013
task_id: TASK-037
title: Knowledge module backend with full-text search
skills: [java-springboot, postgresql, oracle, database-design]
objective: Article CRUD, create-from-ticket, tags/category, FTS adapters per vendor.
scope: [knowledge module]
dependencies: [TASK-033]
allowed_paths: ["backend/src/main/java/com/itsupport/commandcenter/knowledge/**", "backend/src/test/**"]
prohibited_paths: ["frontend/**", "backend/src/main/resources/db/**"]
acceptance_criteria: ["FTS on PG and Oracle", "create-from-ticket pre-fills root cause and solution"]
validation: ["ITs both vendors"]
status: pending
```

```yaml
plan_id: PLAN-013
task_id: TASK-038
title: Knowledge base UI
skills: [react-typescript, enterprise-ui-ux]
objective: Article list/search, editor, detail, create-from-ticket.
scope: [frontend/src/features/knowledge/**]
dependencies: [TASK-037]
allowed_paths: ["frontend/src/features/knowledge/**", "frontend/src/app/routes.tsx", "frontend/src/test/**"]
prohibited_paths: ["backend/**"]
acceptance_criteria: ["markdown rendered sanitized"]
validation: ["component tests"]
status: pending
```

## PLAN-014 — Advanced search

```yaml
plan_id: PLAN-014
task_id: TASK-039
title: Search module (multi-source, filters, ranking)
skills: [java-springboot, postgresql, oracle, testing-quality]
objective: GET /search across tickets, investigations, resolutions, articles.
scope: [search module]
dependencies: [TASK-037]
allowed_paths: ["backend/src/main/java/com/itsupport/commandcenter/search/**", "backend/src/test/**"]
prohibited_paths: ["frontend/**", "backend/src/main/resources/db/**"]
acceptance_criteria: ["multi-keyword AND/phrase", "pagination and sorting", "< 500 ms on 50k fixture (PG)"]
validation: ["ITs both vendors", "timing recorded"]
status: pending
```

```yaml
plan_id: PLAN-014
task_id: TASK-040
title: Advanced search page
skills: [react-typescript, enterprise-ui-ux]
objective: Search UI with filters in URL params.
scope: [frontend/src/features/search/**]
dependencies: [TASK-039]
allowed_paths: ["frontend/src/features/search/**", "frontend/src/app/routes.tsx", "frontend/src/test/**"]
prohibited_paths: ["backend/**"]
acceptance_criteria: ["highlighted matches", "empty state with tips"]
validation: ["component tests"]
status: pending
```

## PLAN-015 — Similar ticket detection

```yaml
plan_id: PLAN-015
task_id: TASK-041
title: Similar historical tickets (API + panel)
skills: [java-springboot, postgresql, oracle, react-typescript]
objective: Informational similar tickets with root cause, resolution, articles, duration, SLA outcome.
scope: [search module similarity, frontend/src/features/search/components/SimilarTicketsPanel*]
dependencies: [TASK-039, TASK-040]
allowed_paths: ["backend/src/main/java/com/itsupport/commandcenter/search/**", "backend/src/test/**", "frontend/src/features/search/**", "frontend/src/features/tickets/**", "frontend/src/test/**"]
prohibited_paths: ["backend/src/main/resources/db/**"]
acceptance_criteria: ["no write side effects (read-only transaction)", "explanation of match shown"]
validation: ["ranking tests", "component tests"]
status: pending
```

## PLAN-016 — Performance analytics

```yaml
plan_id: PLAN-016
task_id: TASK-042
title: Performance metrics and explainable score
skills: [sla-engine, java-springboot, testing-quality]
objective: Metrics of Doc §3.11 and score per ADR-016 with configurable weights.
scope: [analytics module domain/application]
dependencies: [TASK-035]
allowed_paths: ["backend/src/main/java/com/itsupport/commandcenter/analytics/**", "backend/src/test/**"]
prohibited_paths: ["frontend/**", "backend/src/main/resources/db/**"]
acceptance_criteria: ["weights sum = 1 validated", "breaches lower SLA component", "breakdown returned"]
validation: ["score and trend unit tests"]
status: pending
```

```yaml
plan_id: PLAN-016
task_id: TASK-043
title: Snapshots and trends API
skills: [java-springboot, database-design, testing-quality]
objective: Weekly/monthly snapshot job and trend endpoints with filters.
scope: [analytics infrastructure + api]
dependencies: [TASK-042]
allowed_paths: ["backend/src/main/java/com/itsupport/commandcenter/analytics/**", "backend/src/test/**"]
prohibited_paths: ["frontend/**", "backend/src/main/resources/db/**"]
acceptance_criteria: ["past snapshots never rewritten on weight change"]
validation: ["ITs"]
status: pending
```

```yaml
plan_id: PLAN-016
task_id: TASK-044
title: Performance & Productivity page
skills: [react-typescript, enterprise-ui-ux]
objective: Sections resolution/SLA/quality/workload, score breakdown, Recharts trends, filters.
scope: [frontend/src/features/analytics/**]
dependencies: [TASK-043]
allowed_paths: ["frontend/src/features/analytics/**", "frontend/src/app/routes.tsx", "frontend/src/test/**"]
prohibited_paths: ["backend/**"]
acceptance_criteria: ["downward trend rendered when data declines", "charts have accessible summaries"]
validation: ["component tests"]
status: pending
```

## PLAN-006 — Dashboard (built after analytics)

```yaml
plan_id: PLAN-006
task_id: TASK-017
title: Dashboard API
skills: [java-springboot, testing-quality]
objective: GET /dashboard with all Doc §3.1 KPIs and filters.
scope: [analytics/api dashboard]
dependencies: [TASK-043]
allowed_paths: ["backend/src/main/java/com/itsupport/commandcenter/analytics/**", "backend/src/test/**"]
prohibited_paths: ["frontend/**", "backend/src/main/resources/db/**"]
acceptance_criteria: ["every KPI verified against fixture"]
validation: ["ITs"]
status: pending
```

```yaml
plan_id: PLAN-006
task_id: TASK-018
title: Dashboard page
skills: [react-typescript, enterprise-ui-ux]
objective: KPI cards, SLA risk list, charts, filters.
scope: [frontend/src/features/dashboard/**]
dependencies: [TASK-017]
allowed_paths: ["frontend/src/features/dashboard/**", "frontend/src/app/routes.tsx", "frontend/src/test/**"]
prohibited_paths: ["backend/**"]
acceptance_criteria: ["loading/empty/error states", "filters in URL"]
validation: ["component tests"]
status: pending
```

## PLAN-017 — Reporting, imports and exports

```yaml
plan_id: PLAN-017
task_id: TASK-045
title: Import (CSV/Excel) with preview and confirm
skills: [java-springboot, security, testing-quality]
objective: Upload → validation preview → confirm; chunked transactional import; audit.
scope: [importexport module]
dependencies: [TASK-021]
allowed_paths: ["backend/src/main/java/com/itsupport/commandcenter/importexport/**", "backend/src/test/**", "backend/pom.xml"]
prohibited_paths: ["frontend/**", "backend/src/main/resources/db/**"]
acceptance_criteria: ["row errors reported", "duplicates by EasyVista reference handled by explicit choice", "size/row limits"]
validation: ["parser + injection + limit tests"]
status: pending
```

```yaml
plan_id: PLAN-017
task_id: TASK-046
title: Export and import/export UI
skills: [java-springboot, react-typescript, security]
objective: CSV/XLSX export with injection escaping; ImportWizard and ExportDialog.
scope: [importexport/api export, frontend/src/features/importexport/**]
dependencies: [TASK-045]
allowed_paths: ["backend/src/main/java/com/itsupport/commandcenter/importexport/**", "backend/src/test/**", "frontend/src/features/importexport/**", "frontend/src/app/routes.tsx", "frontend/src/test/**"]
prohibited_paths: ["backend/src/main/resources/db/**"]
acceptance_criteria: ["exported cells starting with = + - @ are escaped", "exports audited"]
validation: ["tests"]
status: pending
```

## PLAN-018 — Testing and quality assurance

```yaml
plan_id: PLAN-018
task_id: TASK-047
title: End-to-end suite and regression
skills: [testing-quality]
objective: Playwright flows: login, register, Kanban move, resolve, reopen, search, import.
scope: [tests/e2e/**, tests/playwright.config.ts]
dependencies: [TASK-018, TASK-046, TASK-041, TASK-036]
allowed_paths: ["tests/**"]
prohibited_paths: ["backend/src/main/**", "frontend/src/**"]
acceptance_criteria: ["all flows green against docker compose stack"]
validation: ["Playwright report recorded"]
status: pending
```

```yaml
plan_id: PLAN-018
task_id: TASK-048
title: Oracle compatibility run, coverage gates, dependency scans
skills: [testing-quality, security, oracle]
objective: Full IT suite on Oracle, JaCoCo gates, OWASP Dependency-Check, npm audit.
scope: [backend/pom.xml plugins, frontend/package.json scripts]
dependencies: [TASK-047]
allowed_paths: ["backend/pom.xml", "frontend/package.json", "tests/**"]
prohibited_paths: ["backend/src/main/**", "frontend/src/**"]
acceptance_criteria: ["no unresolved high/critical CVEs", "coverage gates met"]
validation: ["reports recorded"]
status: pending
```

## PLAN-019 — Deployment and documentation

```yaml
plan_id: PLAN-019
task_id: TASK-049
title: Demo data and deployment hardening
skills: [database-design, security, project-documentation]
objective: Demo seed (profile demo), production compose, backup scripts docs.
scope: [backend/src/main/resources/db/demo/**, infrastructure/**]
dependencies: [TASK-048]
allowed_paths: ["backend/src/main/resources/db/demo/**", "infrastructure/**"]
prohibited_paths: ["backend/src/main/java/**", "frontend/src/**"]
acceptance_criteria: ["demo data fictitious only", "no real EasyVista data"]
validation: ["clean install rehearsal"]
status: pending
```

```yaml
plan_id: PLAN-019
task_id: TASK-050
title: Documentation set
skills: [project-documentation]
objective: README, docs/installation.md, docs/user-guide.md, docs/api.md (OpenAPI export), docs/operations.md.
scope: [README.md, docs/**]
dependencies: [TASK-049]
allowed_paths: ["README.md", "docs/**"]
prohibited_paths: ["backend/**", "frontend/**"]
acceptance_criteria: ["install from scratch by docs only", "answers the 11 questions of Doc §8 in the user guide"]
validation: ["owner review"]
status: pending
```
