# Development Phases

Each phase is one plan (`PLAN-NNN`). Tasks for each plan are in `TASK_REGISTRY.md`. Skills are
in `../skills/<name>/SKILL.md`. "Done" always means the Definition of Done in
`../quality/DEFINITION_OF_DONE.md` plus the phase completion conditions below.

---
## PLAN-001 Project foundation and infrastructure
- **Objectives**: Create the runnable skeleton: Maven backend, Vite frontend, Docker Compose with PostgreSQL, local profiles, `.env.example`, README install section.
- **Scope**: `backend/` skeleton (pom, wrapper, application class, health endpoint only), `frontend/` skeleton (app shell placeholder page), `infrastructure/` (Dockerfiles, compose, nginx), `README.md` section.
- **Dependencies**: None.
- **Skills**: java-springboot, react-typescript, project-documentation, security.
- **Tasks**: TASK-001, TASK-002, TASK-003.
- **Acceptance criteria**: `./mvnw verify` passes; `npm run build` and `npm run lint` pass; `docker compose up` starts proxy, backend, postgres and `/api/v1/health` returns UP through the proxy; no secrets in files.
- **Testing**: context-load test; frontend smoke test; compose smoke check recorded.
- **Deliverables**: skeleton projects, compose files, `.env.example`, README "Installation".
- **Completion**: all three tasks completed with evidence.

## PLAN-002 Database architecture and migrations
- **Objectives**: Implement the full relational schema for PostgreSQL and Oracle with Flyway.
- **Scope**: `backend/src/main/resources/db/migration/{postgresql,oracle}`, migration integration tests.
- **Dependencies**: PLAN-001.
- **Skills**: database-design, postgresql, oracle, testing-quality.
- **Tasks**: TASK-004, TASK-005, TASK-006, TASK-007.
- **Acceptance criteria**: All tables in DATABASE_ARCHITECTURE.md exist with constraints and indexes on both vendors; Flyway migrates clean DBs in Testcontainers; naming rules respected.
- **Testing**: Flyway migration IT on PostgreSQL and Oracle; constraint tests (unique, check).
- **Deliverables**: versioned migrations V1..Vn for both vendors; schema documentation update.
- **Completion**: both vendor ITs green; migration pairing checklist complete.

## PLAN-003 Backend foundation
- **Objectives**: Shared kernel, JPA base entities and auditing, error handling, pagination, OpenAPI, Clock, UUID generator, ArchUnit rules.
- **Scope**: `backend/src/main/java/.../shared`, `.../config`, architecture tests.
- **Dependencies**: PLAN-002.
- **Skills**: java-springboot, testing-quality.
- **Tasks**: TASK-008, TASK-009, TASK-010.
- **Acceptance criteria**: ProblemDetail responses for all error types; ArchUnit layer/module rules active; OpenAPI served; `ddl-auto=validate` passes.
- **Testing**: unit tests for UuidGenerator and error mapping; ArchUnit tests; WebMvc tests.
- **Deliverables**: shared kernel, global exception handler, OpenAPI config.
- **Completion**: build green with architecture tests enforced.

## PLAN-004 Authentication and security
- **Objectives**: Session auth, password hashing, roles, CSRF, login lockout, audit of security events, owner bootstrap.
- **Scope**: `identity` module, `config/security`, `audit` module foundation.
- **Dependencies**: PLAN-003.
- **Skills**: security, java-springboot, testing-quality.
- **Tasks**: TASK-011, TASK-012, TASK-013.
- **Acceptance criteria**: All `/api/**` except login/health require authentication; role matrix enforced; lockout works; audit rows written.
- **Testing**: Spring Security tests (401/403 matrix, CSRF, lockout), password encoder tests.
- **Deliverables**: identity + audit modules, security config.
- **Completion**: security test matrix green.

## PLAN-005 Frontend foundation and design system
- **Objectives**: App shell, routing, auth flow, API client, SSE client, design tokens, common components.
- **Scope**: `frontend/src/app`, `components`, `lib`, `hooks`, `features/auth`.
- **Dependencies**: PLAN-004.
- **Skills**: react-typescript, enterprise-ui-ux.
- **Tasks**: TASK-014, TASK-015, TASK-016.
- **Acceptance criteria**: Login/logout works against backend; tokens for priority and SLA states; Empty/Error/Loading components; dark mode; keyboard navigation.
- **Testing**: component tests with RTL + MSW; accessibility checks (axe in tests).
- **Deliverables**: design system and shell.
- **Completion**: lint, type-check, tests green.

## PLAN-006 Dashboard
- **Objectives**: Operational dashboard with KPIs from Doc §3.1, date and priority filters.
- **Scope**: `analytics` read endpoints for dashboard, `features/dashboard`.
- **Dependencies**: PLAN-007, PLAN-009, PLAN-011 (metrics sourced from them); built after PLAN-011 per roadmap.
- **Skills**: java-springboot, react-typescript, enterprise-ui-ux, testing-quality.
- **Tasks**: TASK-017, TASK-018.
- **Acceptance criteria**: Each KPI matches a documented query; filters applied server-side; empty states.
- **Testing**: query ITs with seeded data; component tests.
- **Deliverables**: `GET /dashboard`, DashboardPage.
- **Completion**: KPI values verified against fixture data.

## PLAN-007 Ticket management
- **Objectives**: Ticket CRUD, quick registration, lifecycle with status history, comments, tags, attachments, favorites, categories, priorities, analysts.
- **Scope**: `catalog`, `ticket` modules; `features/tickets`.
- **Dependencies**: PLAN-004, PLAN-005.
- **Skills**: java-springboot, database-design, react-typescript, enterprise-ui-ux, security, testing-quality.
- **Tasks**: TASK-019, TASK-020, TASK-021, TASK-022, TASK-023.
- **Acceptance criteria**: Lifecycle table in APPLICATION_ARCHITECTURE.md §3 enforced; history row per transition; secure attachments; quick registration needs 4 fields.
- **Testing**: lifecycle unit tests (every allowed/forbidden transition), API ITs, attachment security tests, UI tests.
- **Deliverables**: ticket APIs and screens.
- **Completion**: all transition tests green; attachment tests green.

## PLAN-008 Kanban and real-time tracking
- **Objectives**: Kanban board as main view, drag-and-drop transitions, SSE updates, filters, sorting, search.
- **Scope**: `realtime` module, `features/kanban`, SSE client.
- **Dependencies**: PLAN-007, PLAN-009 (SLA countdown on cards; initial version can show "not configured").
- **Skills**: react-typescript, enterprise-ui-ux, java-springboot, testing-quality.
- **Tasks**: TASK-024, TASK-025, TASK-026.
- **Acceptance criteria**: Move persists via status-transition API; second browser tab updates within 2 s; optimistic update rollback on 409; keyboard drag works.
- **Testing**: SSE IT; Kanban component tests; Playwright two-tab test.
- **Deliverables**: Kanban page, SSE stream.
- **Completion**: E2E Kanban test green.

## PLAN-009 SLA engine
- **Objectives**: Priorities, policies, calendars, tracking, deadline and state evaluation, pause rules, scheduler, countdown API.
- **Scope**: `sla` module, `features/sla`, `SlaCountdown` component.
- **Dependencies**: PLAN-007.
- **Skills**: sla-engine, java-springboot, database-design, testing-quality, react-typescript.
- **Tasks**: TASK-027, TASK-028, TASK-029, TASK-030.
- **Acceptance criteria**: Every rule in SLA_ARCHITECTURE.md §5 implemented; no default company SLA values; config UI for policies and calendars.
- **Testing**: mandatory SLA test list (SLA_ARCHITECTURE.md §10), property tests, scheduler IT.
- **Deliverables**: SLA engine, config screens, countdown.
- **Completion**: SLA test suite green with coverage ≥ 90 % lines on `sla.domain`.

## PLAN-010 Investigation management
- **Objectives**: Multiple investigations per ticket, sessions start/pause/stop, time per stage.
- **Scope**: `investigation` module, `features/investigations`.
- **Dependencies**: PLAN-007.
- **Skills**: java-springboot, react-typescript, testing-quality.
- **Tasks**: TASK-031, TASK-032.
- **Acceptance criteria**: All Doc §3.5 fields; session timestamps stored; only one running session per user.
- **Testing**: session state machine tests, API ITs, UI tests.
- **Deliverables**: investigation APIs and UI.
- **Completion**: tests green.

## PLAN-011 Resolution history
- **Objectives**: Resolution cycles, never-overwrite resolutions, durations and SLA outcome per cycle.
- **Scope**: `resolution` module, ResolutionTimeline, ResolveDialog.
- **Dependencies**: PLAN-009, PLAN-010.
- **Skills**: java-springboot, database-design, sla-engine, testing-quality.
- **Tasks**: TASK-033, TASK-034.
- **Acceptance criteria**: Resolution rows immutable; each resolve creates a record; cycle durations and SLA outcome stored.
- **Testing**: immutability tests, cycle tests.
- **Deliverables**: resolution APIs and UI.
- **Completion**: tests green.

## PLAN-012 Reopened ticket management
- **Objectives**: Manual reopen registration, new cycle, dedicated Reopened page with multi-reopen highlighting.
- **Scope**: `resolution` module reopen use case, ReopenedTicketsPage.
- **Dependencies**: PLAN-011.
- **Skills**: java-springboot, react-typescript, enterprise-ui-ux, testing-quality.
- **Tasks**: TASK-035, TASK-036.
- **Acceptance criteria**: All Doc §3.7 columns; reopen reason mandatory; previous SLA performance shown.
- **Testing**: reopen cycle tests (1, 2, n reopenings), page tests.
- **Deliverables**: reopen API and page.
- **Completion**: tests green.

## PLAN-013 Knowledge base
- **Objectives**: Articles (standalone or from resolved ticket), tags, categories, full-text search.
- **Scope**: `knowledge` module, `features/knowledge`, FTS migrations for articles.
- **Dependencies**: PLAN-011.
- **Skills**: java-springboot, database-design, postgresql, oracle, react-typescript.
- **Tasks**: TASK-037, TASK-038.
- **Acceptance criteria**: Create-from-ticket pre-fills fields from latest investigation/resolution; FTS works on both vendors.
- **Testing**: FTS ITs on both vendors, UI tests.
- **Deliverables**: KB APIs and screens.
- **Completion**: tests green on both vendors.

## PLAN-014 Advanced search
- **Objectives**: Multi-keyword search across all fields in Doc §3.14 with filters, sorting, pagination.
- **Scope**: `search` module, `features/search`.
- **Dependencies**: PLAN-013.
- **Skills**: java-springboot, postgresql, oracle, react-typescript, testing-quality.
- **Tasks**: TASK-039, TASK-040.
- **Acceptance criteria**: Search hits in each source type; ranking stable; < 500 ms on 50k-ticket fixture (PG).
- **Testing**: search ITs, performance check recorded.
- **Deliverables**: `/search` API and page.
- **Completion**: tests green.

## PLAN-015 Similar ticket detection
- **Objectives**: Informational similar historical tickets on registration and detail views.
- **Scope**: `search` module similarity, SimilarTicketsPanel.
- **Dependencies**: PLAN-014.
- **Skills**: java-springboot, postgresql, oracle, react-typescript.
- **Tasks**: TASK-041.
- **Acceptance criteria**: Shows problem, root cause, resolution, articles, previous duration and SLA outcome; never applies any change automatically.
- **Testing**: similarity ranking tests with fixtures.
- **Deliverables**: `/tickets/{id}/similar`, panel.
- **Completion**: tests green.

## PLAN-016 Performance analytics
- **Objectives**: Performance & Productivity module, explainable score, trends, snapshots.
- **Scope**: `analytics` module, `features/analytics`.
- **Dependencies**: PLAN-009, PLAN-011, PLAN-012.
- **Skills**: sla-engine, java-springboot, react-typescript, enterprise-ui-ux, testing-quality.
- **Tasks**: TASK-042, TASK-043, TASK-044.
- **Acceptance criteria**: All Doc §3.11/§3.12 metrics; configurable weights; breaches produce declining trend; breakdown visible.
- **Testing**: score and trend unit tests, metric ITs.
- **Deliverables**: analytics APIs, PerformancePage, snapshot job.
- **Completion**: tests green.

## PLAN-017 Reporting and exports (and imports)
- **Objectives**: CSV/Excel import with preview/confirm and CSV/Excel export.
- **Scope**: `importexport` module, ImportWizard, ExportDialog.
- **Dependencies**: PLAN-007.
- **Skills**: java-springboot, security, react-typescript, testing-quality.
- **Tasks**: TASK-045, TASK-046.
- **Acceptance criteria**: Row-level validation report; no partial rows; formula-injection safe export; audited.
- **Testing**: parser tests, injection tests, large-file limit tests.
- **Deliverables**: import/export APIs and UI.
- **Completion**: tests green.

## PLAN-018 Testing and quality assurance
- **Objectives**: Full regression, E2E suite, Oracle compatibility run, security scans, coverage gates.
- **Scope**: `tests/` (E2E, Playwright), test configuration, quality reports.
- **Dependencies**: PLAN-006 to PLAN-017.
- **Skills**: testing-quality, security.
- **Tasks**: TASK-047, TASK-048.
- **Acceptance criteria**: All suites green on PG and Oracle; dependency scans without high/critical unresolved; coverage gates met.
- **Testing**: complete test run recorded as evidence.
- **Deliverables**: test reports in `tests/reports/` (ignored by Git if large).
- **Completion**: QA report approved by owner.

## PLAN-019 Deployment and documentation
- **Objectives**: Production compose, demo data, API docs, install/backup/upgrade guides, user guide.
- **Scope**: `infrastructure/`, `docs/` (to be created), `README.md`, demo seed.
- **Dependencies**: PLAN-018.
- **Skills**: project-documentation, security, database-design.
- **Tasks**: TASK-049, TASK-050.
- **Acceptance criteria**: Fresh machine install by README only; demo data loads under `demo` profile; OpenAPI exported.
- **Testing**: clean install rehearsal recorded.
- **Deliverables**: release-ready documentation and deployment files.
- **Completion**: owner sign-off.
