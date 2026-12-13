# Testing Standards

## 1. Test types

| Type | Tooling | Scope | Required for |
|---|---|---|---|
| Unit | JUnit 5, AssertJ, Mockito / Vitest | Domain rules, mappers, hooks, utilities | Every code task |
| Integration | Spring Boot Test + Testcontainers PostgreSQL | Services + repositories + transactions | Every backend feature task |
| API | `@WebMvcTest` / MockMvc, RestAssured-style MockMvc | Validation, status codes, ProblemDetail, OpenAPI contract | Every endpoint |
| Database | Flyway ITs on PostgreSQL and Oracle | Migrations, constraints, indexes | PLAN-002 and any DB change |
| Security | spring-security-test | 401/403 matrix, CSRF, lockout, uploads, imports | PLAN-004, 007, 017 and new endpoints |
| SLA calculation | JUnit with fixed `Clock`, property-style tests | Mandatory SLA list (SLA_ARCHITECTURE.md §10) | PLAN-009, 011, 012, 016 |
| Frontend component | Vitest + RTL + MSW + axe | Pages, components, a11y | Every UI task |
| End-to-end | Playwright | Critical flows | PLAN-008, 018 |
| Regression | Full backend + frontend suites | Whole system | Before every task completion |
| Architecture | ArchUnit | Layers, module boundaries, no EasyVista | Always on after TASK-010 |

## 2. Mandatory domain test lists (Doc §7)
SLA calculations · priority-based deadlines · business calendars · waiting-time rules ·
reopened ticket cycles · resolution duration · performance scoring · performance trend calculations.

## 3. Rules
- Deterministic: fixed `Clock`, fixed random seeds, no sleeps, no network beyond Testcontainers.
- Isolation: each IT creates its own data; no order dependence.
- Naming: `should<Behavior>When<Condition>`.
- Coverage gates (JaCoCo, enforced from PLAN-018, measured from PLAN-003): `sla.domain` ≥ 90 % lines;
  other `domain` packages ≥ 80 %; overall ≥ 70 %. Frontend: features ≥ 70 % statements.
- Failing or skipped tests block completion. `@Disabled` requires owner approval noted in the task report.

## 4. Evidence
For each executed command record in `state/active-task.json → tests_executed`: command, exit code,
summary line with counts, timestamp. Evidence is copied from real output; fabricating or editing
results is a governance violation.
