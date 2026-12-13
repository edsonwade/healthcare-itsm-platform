# Backend Architecture

Java 21 · Spring Boot 3.x · Maven · Spring MVC · Spring Security · Spring Data JPA / Hibernate ·
Bean Validation · Springdoc OpenAPI · Flyway · SSE (`SseEmitter`).

## 1. Maven layout

Single Maven project (modular monolith, ADR-001) under `backend/`:

```
backend/
├── pom.xml                      # spring-boot-starter-parent, Java 21, enforcer (Java/Maven versions, banned deps)
├── mvnw, .mvn/                  # Maven wrapper (no global Maven install required)
└── src/
    ├── main/java/com/itsupport/commandcenter/
    │   ├── CommandCenterApplication.java
    │   ├── shared/              # kernel: ids, clock, errors, pagination, base entity, events
    │   ├── identity/  catalog/  ticket/  investigation/  resolution/
    │   ├── sla/  knowledge/  search/  analytics/  importexport/  audit/  realtime/
    │   └── config/              # security, jackson, openapi, scheduling, web (no business logic)
    ├── main/resources/
    │   ├── application.yml, application-{local,docker,test,postgres,oracle}.yml
    │   └── db/migration/{common,postgresql,oracle}/   # Flyway (see DATABASE_ARCHITECTURE.md)
    └── test/java/com/itsupport/commandcenter/...      # mirrors main packages
```

## 2. Package structure inside each module

```
com.itsupport.commandcenter.<module>/
├── api/                 # REST controllers + request/response DTOs + DTO mappers (web layer)
│   ├── TicketController.java
│   └── dto/  CreateTicketRequest, TicketResponse, TicketSummaryResponse ...
├── application/         # use cases (application services), commands, queries, ports, events
│   ├── TicketCommandService.java   # @Service @Transactional
│   ├── TicketQueryService.java     # @Transactional(readOnly = true)  ← public API to other modules
│   ├── command/ RegisterTicketCommand ...  (records)
│   └── port/  SearchIndexPort, AttachmentStoragePort ...
├── domain/              # entities, value objects, enums, domain services, repository interfaces
│   ├── Ticket.java, TicketStatus.java, TicketLifecycle.java, EasyVistaReference.java
│   └── TicketRepository.java       # Spring Data interface (allowed in domain per ADR-002)
└── infrastructure/      # adapters: JPA custom queries, file storage, vendor SQL, schedulers
```

Layer rules (verified by architecture tests):
- `domain` depends only on `domain` + `shared` (Jakarta Persistence/Validation annotations allowed, ADR-002; no Spring Web/Security).
- `application` depends on `domain`, `shared`, and other modules' public `application` services/events.
- `api` depends on `application` only; never on repositories; never exposes entities.
- `infrastructure` implements ports; may depend on `domain` and `application`.
- `config` wires beans; no business logic.

## 3. Domain layer conventions

- Aggregates: `Ticket` (root, with status history, comments), `ResolutionCycle` (with resolutions),
  `SlaTracking` (per ticket per cycle), `Investigation` (with sessions), `KnowledgeArticle`,
  `SlaPolicy`, `SlaCalendar`.
- IDs: `UUID` generated in the application by `shared.id.UuidGenerator` (time-ordered v7, ADR-004).
- Status changes only via `ticket.changeStatus(target, reason, comment, actor, clock)`, which
  validates against `TicketLifecycle` and appends history. No public status setter.
- Value objects as Java `record`s: `EasyVistaReference`, `Priority` (P1..P5), `SlaTarget`,
  `BusinessInterval`, `ScoreWeights`.
- Optimistic locking: `@Version long version` on every aggregate root (concurrent Kanban moves → 409).

## 4. Application layer

- Command services: one public method per use case; input is a command record; returns an ID or
  result DTO; `@Transactional`.
- Query services: `@Transactional(readOnly = true)`, return DTO/record projections, never entities.
- Events: e.g. `record TicketStatusChanged(UUID ticketId, TicketStatus from, TicketStatus to, Instant at)`,
  published with `ApplicationEventPublisher`.

## 5. REST controllers and API

- Base path `/api/v1`; resource-oriented; plural nouns; kebab-case.
- Endpoints (initial): `GET/POST /tickets`, `GET/PUT /tickets/{id}`, `POST /tickets/{id}/archive`,
  `POST /tickets/{id}/status-transitions`, `GET /tickets/{id}/status-history`,
  `GET/POST /tickets/{id}/comments`, `POST /tickets/{id}/attachments`,
  `GET/POST /tickets/{id}/investigations`, `POST /investigations/{id}/sessions/{start|pause|stop}`,
  `POST /tickets/{id}/resolutions`, `POST /tickets/{id}/reopenings`, `GET /tickets/reopened`,
  `GET /tickets/{id}/sla`, `GET/PUT /sla/policies`, `GET/PUT /sla/calendars/{id}`,
  `GET /dashboard`, `GET /analytics/performance`, `GET /analytics/trends`,
  `GET /search`, `GET /tickets/{id}/similar`, `GET/POST /knowledge-articles`,
  `POST /imports/preview`, `POST /imports/{id}/confirm`, `GET /exports/tickets?format=csv|xlsx`,
  `GET /stream` (SSE), `POST /auth/login`, `POST /auth/logout`, `GET /auth/me`.
- DTOs are Java records validated with Bean Validation.
- Mapping: hand-written static mappers (no MapStruct unless approved through an ADR).
- Status codes: 201 + `Location` on create; 204 no content; 400 validation; 401/403 security;
  404; 409 lifecycle/optimistic-lock conflict; 413 upload too large; 422 business rule violation.

## 6. Validation

1. Request DTO Bean Validation (`@Valid`) → 400 with field errors.
2. Application checks (existence, EasyVista reference uniqueness) → 404 / 409.
3. Domain invariants (lifecycle, cycle rules, SLA config consistency) → `DomainRuleViolationException` → 422.

## 7. Exception handling

One `GlobalExceptionHandler` (`@RestControllerAdvice`) returns RFC 9457 `ProblemDetail` with
`type`, `title`, `status`, `detail`, `instance`, `errors[]`, `traceId`. Hierarchy in
`shared.error`: `NotFoundException`, `ConflictException`, `DomainRuleViolationException`,
`ForbiddenOperationException`. Never leak stack traces, SQL or file paths.

## 8. Security (summary — see SECURITY_ARCHITECTURE.md)

Session-cookie authentication, CSRF cookie token for the SPA, Argon2/BCrypt password encoder
(`DelegatingPasswordEncoder`), roles `OWNER`, `ANALYST`, `VIEWER`, method security
(`@PreAuthorize`) on configuration endpoints.

## 9. Event handling and real time

- Application events → `realtime` listener (`@TransactionalEventListener(phase = AFTER_COMMIT)`)
  → `SseEmitterRegistry` → connected clients receive `{id, type, ticketId, payload, occurredAt}`.
- Heartbeat every 25 s; emitter timeout 30 min; client reconnects with `Last-Event-ID`.
- `SlaEvaluationScheduler` (`@Scheduled(fixedDelayString = "${app.sla.evaluation-interval:PT1M}")`)
  re-evaluates open tickets and emits `sla.state-changed` only on actual state change.
- `audit` listener records every command event.

## 10. Configuration properties

`app.timezone`, `app.attachments.root`, `app.attachments.max-size`, `app.attachments.allowed-types`,
`app.sla.evaluation-interval`, `app.security.session-timeout`, `app.cors.allowed-origins` (local
profile only). Bound with validated `@ConfigurationProperties` records. Secrets only from
environment variables (`DB_PASSWORD`, `APP_BOOTSTRAP_OWNER_PASSWORD`), never from YAML.

## 11. Testing

JUnit 5, AssertJ, Mockito, Spring Boot test slices (`@WebMvcTest`, `@DataJpaTest`), Testcontainers
(PostgreSQL, Oracle Free) for integration tests (ADR-013). Details in `quality/TESTING_STANDARDS.md`.
