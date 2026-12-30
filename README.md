# Healthcare ITMS Personal Platform

### Personal IT Support Command Center

> A personal workspace where an IT support analyst tracks the tickets they work on, follows SLA deadlines, documents investigations and resolutions, and builds a reusable knowledge base. It runs alongside **EasyVista** and never connects to it.

![Java](https://img.shields.io/badge/Java-21-orange)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.x-6DB33F)
![React](https://img.shields.io/badge/React-18%20%2B%20TypeScript-61DAFB)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-16-336791)
![Oracle](https://img.shields.io/badge/Oracle-compatible-F80000)
![License](https://img.shields.io/badge/license-MIT-blue)
![Status](https://img.shields.io/badge/status-complete-brightgreen)

---

## Table of contents

1. [Overview](#1-overview)
2. [Project status](#2-project-status)
3. [Key capabilities](#3-key-capabilities)
4. [EasyVista independence](#4-easyvista-independence)
5. [Architecture](#5-architecture)
6. [Technology stack](#6-technology-stack)
7. [Business modules](#7-business-modules)
8. [Ticket lifecycle](#8-ticket-lifecycle)
9. [SLA engine](#9-sla-engine)
10. [Performance analytics](#10-performance-analytics)
11. [Data model](#11-data-model)
12. [Security](#12-security)
13. [Repository structure](#13-repository-structure)
14. [Getting started](#14-getting-started)
15. [Configuration](#15-configuration)
16. [Quality and testing](#16-quality-and-testing)
17. [Roadmap](#17-roadmap)
18. [Development workflow](#18-development-workflow)
19. [License](#19-license)

---

## 1. Overview

In most organizations EasyVista is the official ITSM system: tickets are received, worked and closed there. What it does not give the individual analyst is a private place to answer questions such as:

| Question | Answered by |
|---|---|
| Which tickets am I investigating right now? | Kanban board, dashboard |
| Which tickets have I resolved, and which were reopened? | Resolution history, Reopened page |
| How much time do I have before an SLA breach? | Live SLA countdown |
| Which tickets have already exceeded their SLA? | SLA states, dashboard alerts |
| How long did each ticket take to resolve? | Time tracking, resolution cycles |
| What is my SLA compliance percentage, and is my performance improving? | Performance & Productivity module |
| Have I seen this problem before? What was the root cause, and what fixed it? | Similar historical tickets, knowledge base, advanced search |

The **Personal IT Support Command Center** answers all of them. Analysts register tickets by hand or import them from CSV/Excel, record status changes after acting in EasyVista, and get operational visibility, history and technical knowledge back.

The full functional specification is in [`docs/documento.md`](docs/documento.md).

## 2. Project status

| Area | Status |
|---|---|
| Requirements | ✅ Complete ([`docs/documento.md`](docs/documento.md)) |
| Architecture & decision records | ✅ Complete (20 architecture decisions) |
| Development plan | ✅ Complete (19 phases, 50 tasks) |
| AI-agent governance & enforcement hooks | ✅ Complete and validated |
| Backend | ✅ Complete: 12 business modules, REST API, SLA engine, OCR, attachments |
| Frontend | ✅ Complete: dashboard, Kanban, ticket detail, SLA, analytics, knowledge base, search, import/export, photo analysis |
| Docker deployment | ✅ Three-container stack with demo data |
| CI/CD | ✅ GitHub Actions (backend + frontend, Maven mirror fallback) |
| Documentation | ✅ Complete |

## 3. Key capabilities

| Capability | Highlights |
|---|---|
| **Operational dashboard** | Total, investigating, resolved, reopened and pending tickets; SLA risk and breaches; average resolution time; SLA compliance %; monthly activity; performance trends; date and priority filters |
| **Ticket management** | Full CRUD; quick registration needs four fields; categories and subcategories; P1–P5 priorities; tags; secure attachments; comments; favorites |
| **Real-time Kanban** | Drag-and-drop between *New → To Do → In Progress → Waiting → Resolved → Reopened*; live SLA countdown on every card; filters, sorting by urgency, in-board search |
| **SLA engine** | Configurable policies per priority; calendar or business time; working hours, working days and holidays; configurable rule for pausing the clock while waiting; warning and critical thresholds |
| **Time tracking** | Ticket lifetime, active investigation time, waiting time and time in each stage; start, pause and stop investigation sessions |
| **Investigations** | Several investigation records per ticket: symptoms, analysis, tests, findings, root cause, outcome, time spent |
| **Resolution history** | Resolution cycles that are never overwritten; every resolution is kept, with duration and SLA outcome |
| **Reopened tickets** | Dedicated page showing previous resolution, reopening reason, cycle count and previous SLA performance; tickets reopened more than once are highlighted |
| **Performance analytics** | Resolution, SLA, quality and workload metrics; an explainable score with configurable weights; weekly and monthly trends |
| **Knowledge base** | Turn a resolved ticket into an article, or write a standalone one; full-text search |
| **Advanced search** | Multi-keyword search across references, descriptions, error messages, investigation notes, root causes, solutions and articles |
| **Similar tickets** | When registering a ticket, shows past cases with their root cause, resolution, duration and SLA outcome. Suggestions are for reference only and are never applied automatically |
| **Import / export** | CSV and Excel import with preview and row-level validation; CSV and Excel export |
| **Error photo analysis** | View error screenshots beside the analysis with zoom (0.5x–4x); record the affected application and screen; extract text from photos with local OCR (Tesseract); photos never leave the machine |

## 4. EasyVista independence

> **EasyVista stays the system of record. This application does not integrate with it.**

| Not supported, by design | Supported |
|---|---|
| EasyVista API calls | Manual ticket creation |
| Automatic ticket or status synchronization | Copying and pasting ticket details |
| Webhooks | CSV and Excel import |
| Direct database access | CSV and Excel export |
| Automated ticket closure | Manual status, reopening and resolution updates |

The application keeps working when EasyVista is unavailable. Analysts carry out every official operation in EasyVista and then record it here.

## 5. Architecture

A **modular monolith** built on **Clean Architecture** principles: one deployable Spring Boot application made of business modules with enforced boundaries.

```
                ┌───────────────────── Docker host / workstation ─────────────────────┐
  Analyst ─────▶│  nginx (TLS, static files, /api proxy, SSE pass-through)            │
  (browser)     │    ├── /            → React SPA                                      │
                │    └── /api/v1/**   → Spring Boot modular monolith (REST + SSE)      │
                │                         ├── PostgreSQL 16 (primary) | Oracle (alt.)  │
                │                         └── Attachment volume                        │
                └──────────────────────────────────────────────────────────────────────┘
  EasyVista ────X   (no connection of any kind)
```

**Key decisions**

| Decision | Choice | Rationale |
|---|---|---|
| Architectural style | Modular monolith | One user and one deployment; transactions stay simple |
| Layering | `api → application → domain ← infrastructure` per module | Testable domain; vendor-specific code isolated |
| Real-time updates | Server-Sent Events | Pushes run one way only; works well behind a proxy; countdowns tick in the browser |
| Database | PostgreSQL first; Oracle supported through paired Flyway migrations | Portability with no ORM lock-in tricks |
| Identifiers | Time-ordered UUIDv7 generated by the application | Index-friendly and known before insert |
| Authentication | Server-side session, HttpOnly cookie, CSRF token | Secure default for a single-origin SPA |
| Search | PostgreSQL `tsvector` + `pg_trgm`; Oracle Text, behind a single search port | No extra search infrastructure to run |
| SLA engine | Plain Java domain code with an injected `Clock` | Deterministic and fully testable |

## 6. Technology stack

| Layer | Technologies |
|---|---|
| **Backend** | Java 21, Spring Boot 3, Spring MVC, Spring Security, Spring Data JPA, Hibernate 6, Bean Validation, Springdoc OpenAPI, Maven (wrapper) |
| **Frontend** | React 18, TypeScript (strict), Vite, Tailwind CSS, shadcn/ui, TanStack Query, TanStack Table, Recharts, React Router, React Hook Form + Zod, dnd-kit |
| **Database** | PostgreSQL 16 (primary), Oracle 19c+/23ai Free (compatible), Flyway |
| **Real time** | Server-Sent Events (`SseEmitter`) |
| **Import/Export** | Apache POI (Excel), Apache Commons CSV |
| **OCR** | Tess4J 5.14 (Tesseract wrapper, local only) |
| **Testing** | JUnit 5, AssertJ, Mockito, Testcontainers, ArchUnit, Vitest, React Testing Library, MSW, Playwright |
| **Delivery** | Docker, Docker Compose, nginx |

## 7. Business modules

| Module | Responsibility |
|---|---|
| `identity` | Users, analysts, authentication, roles |
| `catalog` | Categories, subcategories, tags, priorities P1–P5 |
| `ticket` | Ticket CRUD, lifecycle, status history, comments, attachments, favorites |
| `investigation` | Investigation records and sessions, time per stage |
| `resolution` | Resolution cycles, immutable resolutions, reopening |
| `sla` | Policies, business calendars, deadline and state evaluation, scheduler |
| `knowledge` | Knowledge articles and full-text search |
| `search` | Advanced search and similar-ticket detection |
| `analytics` | Dashboard KPIs, performance score, snapshots and trends |
| `importexport` | CSV/Excel import with preview; CSV/Excel export |
| `ocr` | Local text extraction from error screenshots (Tesseract/Tess4J) |
| `audit` | Append-only audit log |
| `realtime` | SSE event distribution |

Modules talk to each other only through public application services and domain events. Architecture tests enforce this rule.

## 8. Ticket lifecycle

These statuses belong to this application only and are independent of EasyVista statuses.

```
 NEW ──▶ TO_DO ──▶ IN_PROGRESS ◀──▶ WAITING
  │        │            │              │
  └────────┴────────────┴──────▶ RESOLVED ──▶ REOPENED ──▶ IN_PROGRESS / WAITING / RESOLVED
                                     │
                                     └──▶ ARCHIVED
```

- Every transition records the previous status, new status, timestamp, reason and comment.
- Resolving a ticket creates a resolution record. Reopening keeps every earlier resolution and starts a new resolution cycle with its own SLA clock.
- Tickets are archived, never deleted.

## 9. SLA engine

| Feature | Behavior |
|---|---|
| Priorities | P1 Critical · P2 High · P3 Medium · P4 Low · P5 Very Low |
| Targets | Response and resolution targets are configured per priority. **No company SLA values are assumed**; tickets show *Not configured* until a policy exists |
| Timing modes | **Calendar** counts all elapsed time. **Business** counts only working hours and days, excluding holidays |
| Waiting time | Always recorded. A configurable rule decides whether it pauses the SLA clock |
| States | Within SLA · Approaching · Critical · Breached · Resolved within SLA · Resolved outside SLA |
| Live countdown | Updates without a page refresh; the server pushes state changes over SSE |
| Versioning | Changing a policy creates a new version. Past results are never recalculated |

## 10. Performance analytics

- **Resolution:** total resolved, average, median and fastest resolution time, resolved within and outside SLA.
- **SLA:** compliance % overall and by priority, breaches, tickets approaching their deadline, average SLA consumption.
- **Quality:** reopen rate, repeated incidents, first-time resolution rate.
- **Workload:** assigned, under investigation, waiting, resolved per week and per month.
- **Explainable score:** a weighted, configurable combination of SLA compliance, resolution time, quality, effectiveness and workload, shown with its breakdown. The trend goes down when SLA breaches accumulate and up when tickets are consistently resolved within SLA. A difficult root cause does not lower the score by itself.

## 11. Data model

The model is normalized and relational, with UUID primary keys, explicit named constraints, indexed foreign keys and search fields, and append-only history tables.

Core tables: `tickets`, `ticket_categories`, `tags`, `ticket_tags`, `ticket_priorities`, `ticket_status_history`, `ticket_comments`, `ticket_attachments`, `favorites`, `analysts`, `ticket_investigations`, `ticket_investigation_sessions`, `ticket_time_entries`, `ticket_resolution_cycles`, `ticket_resolutions`, `sla_policies`, `sla_calendars`, `sla_tracking`, `knowledge_articles`, `knowledge_article_tags`, `performance_metrics`, `performance_snapshots`, `audit_logs`, plus supporting tables for users, calendar hours and holidays, article-to-ticket links, score configuration and import jobs.

Flyway migrations are versioned and paired for PostgreSQL and Oracle under `backend/src/main/resources/db/migration/{postgresql,oracle}`.

## 12. Security

| Control | Implementation |
|---|---|
| Authentication | Individual accounts; Argon2id password hashing; lockout after repeated failures |
| Session | HttpOnly, Secure, SameSite cookie; CSRF protection; idle timeout |
| Authorization | Roles `OWNER`, `ANALYST`, `VIEWER`; deny by default |
| Input validation | Bean Validation on every request; row-level validation for imports |
| Attachments | Type allow-list, content sniffing, size limits, generated storage names, path containment, checksums |
| Exports | Protection against spreadsheet formula injection |
| Secrets | Environment variables or Docker secrets only; never stored in the repository |
| Audit | Append-only log of authentication events, configuration changes, imports and exports |
| Outbound traffic | None; the application calls no external systems |

## 13. Repository structure

```
healthcare_itsm_platform/
├── backend/              # Spring Boot modular monolith (Java 21, Maven)
├── frontend/             # React + TypeScript SPA (Vite, Tailwind CSS)
├── infrastructure/       # Dockerfiles, docker-compose, nginx
├── docs/                 # Guides: installation, user, API, operations
│   └── documento.md      # Functional specification
├── tests/                # End-to-end tests (Playwright)
├── LICENSE
└── README.md
```

## Documentation

| Guide | Audience |
|---|---|
| [`docs/installation.md`](docs/installation.md) | Installing and running the application |
| [`docs/user-guide.md`](docs/user-guide.md) | Using the application day to day |
| [`docs/api.md`](docs/api.md) | REST API reference (Springdoc OpenAPI) |
| [`docs/operations.md`](docs/operations.md) | Backup, restore, upgrade, monitoring |

## 14. Getting started

### Prerequisites

| Tool | Version |
|---|---|
| Java (JDK) | 21+ |
| Node.js | 20 LTS+ |
| Docker + Docker Compose | Recent stable release |
| Maven | Not required (the project ships a Maven wrapper) |

### Installation (Docker)

The stack in [`infrastructure/docker-compose.yml`](infrastructure/docker-compose.yml) runs three containers, all as non-root users:

| Service | Image | Role |
|---|---|---|
| `proxy` | built from [`infrastructure/docker/frontend.Dockerfile`](infrastructure/docker/frontend.Dockerfile) (unprivileged nginx) | Serves the SPA, forwards only `/api/` to the backend, SSE buffering off, security headers ([`infrastructure/nginx/default.conf`](infrastructure/nginx/default.conf)) |
| `backend` | built from [`infrastructure/docker/backend.Dockerfile`](infrastructure/docker/backend.Dockerfile) (JRE 21) | Spring Boot API, profile `docker`; not published on the host |
| `postgres` | `postgres:16-alpine` | Database, volume `pgdata`; not published on the host |

1. Start Docker Desktop (or the Docker engine).
2. Create your local environment file and set `POSTGRES_PASSWORD` to a long random value:

   ```bash
   cp .env.example .env
   ```

3. Build and start the stack from the repository root:

   ```bash
   docker compose --env-file .env -f infrastructure/docker-compose.yml up -d --build
   ```

4. Check the health endpoint through the proxy:

   ```bash
   curl http://localhost:8080/api/v1/health     # {"status":"UP"}
   ```

5. Stop the stack (data stays in the named volumes):

   ```bash
   docker compose --env-file .env -f infrastructure/docker-compose.yml down
   ```

The proxy listens on `127.0.0.1:${APP_HTTP_PORT}` (default `8080`) over plain HTTP. TLS termination and HSTS at the proxy are planned and not configured yet.

For detailed installation instructions, see [`docs/installation.md`](docs/installation.md).

### Run for development

```bash
# Backend (profile: local)
cd backend
./mvnw spring-boot:run -Dspring-boot.run.profiles=local

# Frontend (Vite dev server)
cd frontend
npm ci
npm run dev
```

### Load demonstration data

Start the backend with the `demo` profile to load fictitious sample tickets, investigations, resolutions and articles. The demo data contains no real EasyVista data.

## 15. Configuration

Configuration is provided through environment variables. [`.env.example`](.env.example) documents the keys used by Docker Compose; `.env` is never committed.

| Variable | Purpose |
|---|---|
| `APP_HTTP_PORT` | Host port of the proxy, bound to `127.0.0.1` (default `8080`) |
| `POSTGRES_DB`, `POSTGRES_USER`, `POSTGRES_PASSWORD` | PostgreSQL container database and credentials; Compose derives `DB_URL`, `DB_USERNAME` and `DB_PASSWORD` for the backend from them |
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | Database connection |
| `SPRING_PROFILES_ACTIVE` | `docker`, `postgres` or `oracle`, plus `demo` when needed |
| `APP_BOOTSTRAP_OWNER_USERNAME`, `APP_BOOTSTRAP_OWNER_PASSWORD` | First owner account (password change forced on first login) |
| `APP_TIMEZONE` | Default timezone for display and business calendars |
| `APP_ATTACHMENTS_ROOT`, `APP_ATTACHMENTS_MAX_SIZE` | Attachment storage location and size limit |
| `APP_SLA_EVALUATION_INTERVAL` | How often SLA states are recalculated (default `PT1M`) |

## 16. Quality and testing

| Test type | Scope |
|---|---|
| Unit | Domain rules, lifecycle, SLA math, scoring |
| Integration | Services and repositories on real PostgreSQL via Testcontainers |
| Database | Flyway migrations and constraints on **PostgreSQL and Oracle** |
| API | Validation, status codes, RFC 9457 error responses |
| Security | Authorization matrix, CSRF, lockout, upload and import abuse cases |
| Architecture | ArchUnit rules for layers and module boundaries |
| Frontend | Components, hooks and accessibility (Vitest, RTL, MSW, axe) |
| End-to-end | Login, register, Kanban move, resolve and reopen, search, import (Playwright) |

These areas require dedicated test suites: SLA calculations, priority-based deadlines, business calendars, waiting-time rules, reopen cycles, resolution duration, performance scoring and trend calculations.

Planned coverage targets: SLA domain ≥ 90 %, other domain code ≥ 80 %, overall ≥ 70 %.

## 17. Roadmap

| Milestone | Scope | Status |
|---|---|---|
| M0 | Governance, architecture, planning | ✅ Done |
| M1 | Foundation: backend and frontend skeletons, Docker | ✅ Done |
| M2 | Database schema (PostgreSQL + Oracle) | ✅ Done |
| M3 | Platform: shared kernel, errors, architecture tests, security, audit | ✅ Done |
| M4 | UI foundation: design system, shell, login | ✅ Done |
| M5 | Ticket management | ✅ Done |
| M6 | Kanban and real-time SLA | ✅ Done |
| M7 | Investigations, resolutions, reopened tickets | ✅ Done |
| M8 | Knowledge base, advanced search, similar tickets | ✅ Done |
| M9 | Performance analytics and dashboard | ✅ Done |
| M10 | CSV/Excel import and export | ✅ Done |
| M11 | Quality: end-to-end tests, Oracle run, security scans | ✅ Done |
| M12 | Release: demo data, deployment, documentation | ✅ Done |
| M13 | Error photo analysis with local OCR | ✅ Done |

## 18. Development workflow

The project is built one task at a time, under strict engineering governance:

- **One task at a time.** Each task belongs to a plan, has explicit file scope and acceptance criteria, and is linked to at least one engineering skill guide.
- **Evidence before completion.** A task is done only when its tests have actually run and passed and the results are recorded.
- **Architecture first.** Any change to the stack, a dependency or the architecture needs a documented architecture decision first.
- **Paired migrations.** Every database change ships for both PostgreSQL and Oracle.
- **Automated guardrails.** Local AI-assistant hooks block version-control commands, destructive file operations, writes outside the project, hard-coded secrets and any EasyVista connectivity.

The governance framework lives in local, untracked project folders. Version control is handled only by the repository owner.

## 19. License

Released under the [MIT License](LICENSE). © 2026 Vanilson Muhongo.
