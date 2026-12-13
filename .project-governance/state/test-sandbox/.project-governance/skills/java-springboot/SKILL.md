---
name: java-springboot
description: Backend implementation rules for the PITSCC Spring Boot 3 / Java 21 modular monolith (modules, layers, REST, validation, errors, events, transactions).
---

# Skill: java-springboot

## Purpose
Implement backend code that conforms to `architecture/BACKEND_ARCHITECTURE.md` and
`APPLICATION_ARCHITECTURE.md`, consistently across all modules.

## When to use
Any task that creates or changes Java code under `backend/src/main/java` or backend tests, or the
Maven build (`backend/pom.xml`).

## Required knowledge
Java 21 (records, sealed types, pattern matching), Spring Boot 3.x, Spring MVC, Spring Data JPA,
Hibernate 6, Jakarta Validation, Spring application events and `@TransactionalEventListener`,
Springdoc OpenAPI, Maven wrapper.

## Technical standards
- Java 21 language level; `maven-enforcer-plugin` requires Java ≥ 21 and Maven ≥ 3.9.
- Constructor injection only (no field `@Autowired`); `final` fields; no Lombok (not approved).
- Base package `com.itsupport.commandcenter.<module>.{api,application,domain,infrastructure}`.
- DTOs are records in `api/dto`; commands/queries are records in `application/command|query`.
- Controllers: thin; validate with `@Valid`; return DTOs; map with static mappers; never return entities.
- Command services `@Transactional`; query services `@Transactional(readOnly = true)` returning projections.
- Errors: throw `shared.error` exceptions; never build error JSON in controllers.
- Time: inject `Clock`; never call `Instant.now()`/`LocalDateTime.now()` without the clock.
- IDs: `UuidGenerator.next()`; never `UUID.randomUUID()` for entity IDs.
- Entities: `@Version` on aggregate roots; no public setters for state governed by rules (status, cycles).
- Logging: SLF4J, parameterized messages, no personal data or secrets.

## Project conventions
- Class suffixes: `*Controller`, `*CommandService`, `*QueryService`, `*Repository`, `*Request`, `*Response`, `*Command`, `*Event`, `*Port`, `*Adapter`.
- REST paths `/api/v1/<plural-kebab>`; transitions as sub-resources (`/status-transitions`, `/reopenings`).
- Events: past-tense records (`TicketReopened`) published from application services.
- Configuration properties: `app.*`, bound to validated `@ConfigurationProperties` records.

## Allowed operations
Create/modify Java sources and tests in the task's allowed paths; add dependencies **only** if
listed in an Accepted ADR; run `./mvnw` (or `mvnw.cmd`) goals `compile`, `test`, `verify`, `spotless:check` if configured.

## Prohibited operations
- Cross-module repository or entity access; business logic in controllers or `config`.
- Native SQL outside `infrastructure` adapters; string-concatenated SQL/JPQL.
- Any EasyVista client, URL, credential, or outbound HTTP client.
- Changing Flyway migrations (database-design skill tasks only) or `ddl-auto` other than `validate`.
- Disabling tests, `@Disabled` without an owner-approved reason, `-DskipTests` as evidence.

## Implementation guidelines
1. Start from the domain: entity/value object + invariants + unit tests.
2. Add application service (command/query) + events.
3. Add API DTOs, controller, mapper, OpenAPI annotations (`@Operation`, `@ApiResponse`).
4. Wire event listeners (audit, realtime) with `AFTER_COMMIT` when not part of the invariant.
5. Add integration tests (Testcontainers PostgreSQL) for the endpoint.
6. Run `./mvnw verify` and record the summary.

## Testing requirements
Unit tests for domain logic (no Spring); `@WebMvcTest` for controller validation/error mapping;
`@SpringBootTest` + Testcontainers for flows; ArchUnit rules must stay green.

## Validation checklist
- [ ] Layers and module boundaries respected (ArchUnit green)
- [ ] No entity in API responses; DTOs validated
- [ ] Clock and UuidGenerator used
- [ ] ProblemDetail errors for new failure modes
- [ ] OpenAPI annotations present
- [ ] `./mvnw verify` green, output recorded as evidence

## Related plans
PLAN-001, 003, 004, 006, 007, 008, 009, 010, 011, 012, 013, 014, 015, 016, 017.

## Related tasks
TASK-001, 008–013, 017, 019–022, 024, 027–029, 031, 033, 035, 037, 039, 041–043, 045, 046.
