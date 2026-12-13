# Application Architecture

Style: **modular monolith** (ADR-001) with **Clean Architecture layering inside each module** (ADR-002).

## 1. Business modules

| Module | Owns (tables) | Main capabilities | Publishes events |
|---|---|---|---|
| `shared` | — | IDs, clock, error model, pagination, base audit fields | — |
| `identity` | `app_users`, `analysts` | Login, password hashing, roles, analyst registry | `AnalystCreated` |
| `catalog` | `ticket_categories`, `tags`, `ticket_priorities` | Category/subcategory tree, tags, P1–P5 definitions and colors | — |
| `ticket` | `tickets`, `ticket_tags`, `ticket_status_history`, `ticket_comments`, `ticket_attachments`, `favorites` | CRUD, quick registration, lifecycle, Kanban moves, comments, attachments, favorites | `TicketCreated`, `TicketUpdated`, `TicketStatusChanged` |
| `investigation` | `ticket_investigations`, `ticket_investigation_sessions`, `ticket_time_entries` | Investigation records, start/pause/stop sessions, time per stage | `InvestigationSessionStarted`, `InvestigationSessionStopped` |
| `resolution` | `ticket_resolution_cycles`, `ticket_resolutions` | Resolution cycles, never-overwrite resolutions, reopening, reopened page | `TicketResolved`, `TicketReopened` |
| `sla` | `sla_policies`, `sla_calendars`, `sla_calendar_working_hours`, `sla_calendar_holidays`, `sla_tracking` | Policy config, business calendar, deadline and remaining time, pause rules, state evaluation | `SlaStateChanged`, `SlaBreached` |
| `knowledge` | `knowledge_articles`, `knowledge_article_tags`, `knowledge_article_tickets` | Articles from resolved tickets or standalone, full-text search | `KnowledgeArticlePublished` |
| `search` | search indexes | Advanced search; similar historical tickets (informational only) | — |
| `analytics` | `performance_metrics`, `performance_snapshots`, `performance_score_config` | Dashboard KPIs, explainable performance score, trends | — |
| `importexport` | `import_jobs`, `import_job_rows` | CSV/Excel import with preview + confirmation, CSV/Excel export | `TicketsImported` |
| `audit` | `audit_logs` | Append-only audit of data-changing and security events | — |
| `realtime` | — | SSE emitter registry, event fan-out | — |

## 2. Module dependency rules

```
shared      ◀── every module
identity    ◀── ticket, investigation, analytics
catalog     ◀── ticket, knowledge, sla
ticket      ◀── investigation, resolution, sla, knowledge, search, analytics, importexport
sla         ◀── analytics, ticket (read-only through SlaQueryService)
resolution  ◀── analytics, search, knowledge
audit, realtime: consume events only
```

- A module calls another module **only** through its public `application` services
  (e.g. `TicketQueryService`) or by listening to its events; never through another module's
  repositories or entities.
- No dependency cycles. Reactions that must be atomic with the command (status history, SLA
  tracking row, resolution cycle) are synchronous application-service calls in the same
  transaction. Side reactions (audit, SSE, analytics refresh) are `AFTER_COMMIT` event listeners.
- Boundaries are verified by architecture tests (ArchUnit, ADR-014).

## 3. Ticket lifecycle (application-owned, independent of EasyVista)

States: `NEW, TO_DO, IN_PROGRESS, WAITING, RESOLVED, REOPENED, ARCHIVED`.

| From | Allowed targets | Side effects |
|---|---|---|
| NEW | TO_DO, IN_PROGRESS, WAITING, RESOLVED, ARCHIVED | first-response timestamp on first move out of NEW |
| TO_DO | IN_PROGRESS, WAITING, RESOLVED, ARCHIVED | — |
| IN_PROGRESS | TO_DO, WAITING, RESOLVED | investigation-start timestamp on first entry |
| WAITING | TO_DO, IN_PROGRESS, RESOLVED | waiting interval closed; SLA resumes when pause rule applies |
| RESOLVED | REOPENED, ARCHIVED | entering RESOLVED creates a resolution record and closes the cycle |
| REOPENED | IN_PROGRESS, WAITING, RESOLVED | entering REOPENED requires reason; opens a new resolution cycle and SLA tracking |
| ARCHIVED | — (terminal; `unarchive` command restores previous status, audited) | — |
| any | same state | rejected with 409 |

Every transition writes `ticket_status_history` (previous, new, changed_at, reason, comment, actor).
Kanban columns map 1:1 to states except `ARCHIVED` (hidden from the board).

## 4. Use-case catalogue

- Ticket: `RegisterTicket` (quick mode: reference, subject, priority, received_at), `UpdateTicket`,
  `ChangeTicketStatus`, `ArchiveTicket`, `UnarchiveTicket`, `AddComment`, `UploadAttachment`, `ToggleFavorite`.
- Investigation: `RecordInvestigation`, `StartSession`, `PauseSession`, `StopSession`.
- Resolution: `ResolveTicket`, `ReopenTicket`, `ListReopenedTickets`.
- SLA: `ConfigureSlaPolicy`, `ConfigureCalendar`, `EvaluateSla`, `GetSlaStatus`.
- Knowledge: `CreateArticle`, `CreateArticleFromTicket`, `SearchArticles`.
- Search: `AdvancedSearch`, `FindSimilarTickets`.
- Analytics: `GetDashboard`, `GetPerformance`, `GetTrends`, `ComputeSnapshot`.
- Import/export: `PreviewImport`, `ConfirmImport`, `ExportTickets`.

## 5. Cross-cutting concerns

| Concern | Approach |
|---|---|
| Time | Injected `java.time.Clock`; all instants stored UTC; user timezone in settings |
| Transactions | One transaction per command service method; queries read-only |
| Validation | Bean Validation on DTOs; invariants in domain objects |
| Errors | RFC 9457 `ProblemDetail` from one `@RestControllerAdvice` |
| Audit | Event listener writes `audit_logs` for every command |
| Pagination | `page`, `size` (max 200), `sort`; `PageResponse<T>` |
| API docs | Springdoc OpenAPI at `/api/docs`, authenticated outside the `local` profile |
| EasyVista | No adapter, client, URL or credential exists anywhere in the code base (ADR-007) |
