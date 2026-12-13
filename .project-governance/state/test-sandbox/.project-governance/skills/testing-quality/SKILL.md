---
name: testing-quality
description: Testing and quality rules for PITSCC (test pyramid, Testcontainers, SLA/score test lists, E2E, coverage gates, evidence recording).
---

# Skill: testing-quality

## Purpose
Produce real, reproducible evidence that each task works and nothing regressed.

## When to use
Every task that changes code (in addition to its domain skill), and PLAN-018 tasks.

## Required knowledge
JUnit 5, AssertJ, Mockito, Spring Boot test slices, Testcontainers, ArchUnit, jqwik or JUnit
parameterized tests for property-style checks, Vitest, RTL, MSW, Playwright, JaCoCo.

## Technical standards
- Test names describe behavior: `shouldRejectTransitionFromArchivedToInProgress`.
- Given/When/Then structure; one behavior per test; fixed `Clock` for time logic.
- No `Thread.sleep` in tests (use Awaitility or fake timers).
- No mocks of the class under test; mock only ports/external boundaries.
- Integration tests use Testcontainers (never a shared/remote database).
- Coverage gates (JaCoCo): `sla.domain` ≥ 90 % lines, domain packages ≥ 80 %, overall ≥ 70 %.

## Project conventions
- Backend unit tests `*Test`, integration tests `*IT` (Failsafe), architecture tests in `architecture` package.
- Frontend tests in `__tests__` next to the feature; E2E in `tests/e2e`.
- Mandatory SLA/score test list: SLA_ARCHITECTURE.md §10 and Doc §7.

## Allowed operations
Run `./mvnw test|verify`, `./mvnw verify -Poracle-it`, `npm run test|lint|typecheck`,
`npx playwright test` (local browsers already installed in project node_modules).

## Prohibited operations
- Generating, editing or summarizing test results that were not actually produced.
- Skipping/ignoring failing tests to pass a gate; lowering coverage gates without an ADR.
- Running tests against non-local systems.

## Implementation guidelines
1. Write the failing test first for domain rules (TDD for SLA, lifecycle, scoring).
2. Make it pass; refactor.
3. Add integration test for the API contract.
4. Run the full module suite, then `./mvnw verify` / `npm run test`.
5. Record evidence: exact command, exit code, test counts (passed/failed/skipped), date.

## Testing requirements
Unit, integration, API, database (migrations/constraints), security (401/403/CSRF), SLA
calculation, regression (full suite before completion).

## Validation checklist
- [ ] New behavior covered by tests
- [ ] Full suite run, zero failures
- [ ] Evidence recorded in `state/active-task.json → evidence`
- [ ] Coverage gates (when configured) met

## Related plans
PLAN-002, 003, 004, 006, 007, 008, 009, 010, 011, 012, 014, 016, 017, 018.

## Related tasks
TASK-008–010, 012, 017, 020, 021, 024, 026–028, 031, 033, 035, 039, 042, 043, 045, 047, 048.
