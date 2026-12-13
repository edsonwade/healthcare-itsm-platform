# System Architecture

Source requirements: `Doc/documento.md`. Decisions referenced as `ADR-NNN` are in
`ARCHITECTURE_DECISIONS.md`.

## 1. System boundary

PITSCC is a **personal, self-hosted** workspace for one IT analyst (optionally a few analysts
registered as data, not as tenants). It is **fully independent of EasyVista** (ADR-007).

```
                 ┌──────────────────────── PITSCC (Docker host / workstation) ─────────────────────────┐
 Analyst ──HTTPS─▶│  Reverse proxy (nginx)                                                            │
 (browser)        │     ├── /            → React SPA (static build)                                    │
                  │     └── /api, /api/stream → Spring Boot modular monolith (REST + SSE)             │
                  │                               ├── PostgreSQL 16 (primary)  or  Oracle 19c+ (alt)   │
                  │                               └── Attachment volume (filesystem)                  │
                  └────────────────────────────────────────────────────────────────────────────────────┘
 EasyVista ──────X  (no connection of any kind; the analyst copies data manually or via CSV/Excel files)
```

Outside the boundary: EasyVista, corporate directories, email, external APIs. None are called.

## 2. Main components

| Component | Technology | Responsibility |
|---|---|---|
| Web client | React + TypeScript + Tailwind + shadcn/ui + TanStack Table/Query + Recharts | Dashboard, Kanban, ticket CRUD, investigations, SLA countdowns, analytics, knowledge base, search, import/export UI |
| API server | Java 21, Spring Boot 3, Spring MVC, Spring Security, Spring Data JPA/Hibernate, Bean Validation, Springdoc | Business rules, SLA engine, analytics, search, import/export, auth, audit, real-time events |
| Real-time channel | Server-Sent Events (`/api/stream`) (ADR-006) | Push ticket/status/SLA change events to open browser tabs |
| SLA scheduler | Spring `@Scheduled` inside the monolith | Periodically recompute SLA states (approaching / critical / breached) and emit events |
| Database | PostgreSQL (primary), Oracle (compatible) via Flyway (ADR-003, ADR-005) | Durable relational storage, full-text search indexes |
| File storage | Local volume `/data/attachments` (ADR-012) | Attachment binaries; metadata in `ticket_attachments` |
| Reverse proxy | nginx | TLS termination, static files, `/api` proxy, SSE buffering disabled |

## 3. Communication patterns

- Browser → API: JSON over HTTPS, REST resources under `/api/v1/**`, session cookie + CSRF token (ADR-008).
- API → Browser: SSE stream `/api/v1/stream` with typed events (`ticket.updated`, `ticket.status-changed`, `sla.state-changed`, `kanban.moved`).
- Clock-based UI: SLA countdowns tick client-side from server-provided `deadlineAt`/`remainingBusinessSeconds` and are re-synced on every SSE event and on React Query refetch.
- Module ↔ module inside the monolith: application-service calls through published interfaces plus Spring application events (`TicketStatusChanged`, `TicketResolved`, `TicketReopened`) (see `APPLICATION_ARCHITECTURE.md`).
- Import/export: file upload (CSV/XLSX) → validation preview → explicit confirmation → transactional import.

## 4. Data flow (primary scenarios)

1. **Register ticket**: form → `POST /api/v1/tickets` → ticket module persists ticket, initial status history, SLA tracking row (sla module computes deadline from priority policy + calendar) → similar-ticket suggestions returned by `GET /api/v1/tickets/{id}/similar` → SSE `ticket.created`.
2. **Move on Kanban**: drag card → `POST /api/v1/tickets/{id}/status-transitions` (reason, comment) → lifecycle validates transition → status history row → SLA clock paused/resumed per waiting rule → resolution cycle opened/closed → SSE `ticket.status-changed`.
3. **Resolve / reopen**: Resolved creates a `ticket_resolutions` record inside the current `ticket_resolution_cycles` row; Reopened closes nothing, preserves all history and opens a new cycle.
4. **Analytics**: nightly + on-demand job writes `performance_snapshots`; dashboard reads aggregates via read-optimized queries.
5. **Search**: query → search module → `SearchPort` (PostgreSQL `tsvector` / Oracle Text) → ranked results across tickets, investigations, resolutions and knowledge articles.

## 5. Security boundaries

| Boundary | Control |
|---|---|
| Internet/LAN → proxy | HTTPS only, HSTS, security headers |
| Proxy → API | Only `/api/**` forwarded; actuator restricted to `health` |
| API entry | Spring Security filter chain: authentication, CSRF, role checks, rate limit on login |
| API → DB | Dedicated least-privilege DB user; credentials only from environment variables / Docker secrets |
| API → filesystem | Attachments stored under a configured root with generated names; no user-controlled paths |
| Outbound network | None required; no outbound HTTP clients are part of the design |

Details: `SECURITY_ARCHITECTURE.md`.

## 6. Deployment architecture

- `infrastructure/docker/`: multi-stage Dockerfiles for backend (Maven build → JRE 21 runtime, non-root) and frontend (Node build → nginx).
- `infrastructure/docker-compose.yml`: `proxy`, `backend`, `postgres`, named volumes `pgdata`, `attachments`.
- `infrastructure/docker-compose.oracle.yml`: optional override using an Oracle Free image for compatibility testing.
- Configuration via Spring profiles: `local`, `docker`, `test`, `postgres`, `oracle`.
- Secrets via `.env` (never committed; `.env.example` documents keys) or Docker secrets.
- Backups: `pg_dump` documented in installation guide; attachment volume backed up alongside.

## 7. Quality attributes

| Attribute | Target |
|---|---|
| Availability | Single-node personal use; restart-safe; no dependency on EasyVista uptime |
| Performance | Kanban (≤ 500 open tickets) loads < 1 s; search < 500 ms on 50k tickets |
| Traceability | Every status change, resolution, reopening and admin config change is persisted and audited |
| Portability | Runs on PostgreSQL or Oracle without code changes outside infrastructure adapters |
| Maintainability | Modular monolith with enforced module boundaries and layer rules |
