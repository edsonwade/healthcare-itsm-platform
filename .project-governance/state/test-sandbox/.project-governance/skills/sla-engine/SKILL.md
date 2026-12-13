---
name: sla-engine
description: SLA engine rules for PITSCC (priority policies, business calendars, deadline and consumption math, waiting pauses, states, cycles, performance score inputs).
---

# Skill: sla-engine

## Purpose
Implement `architecture/SLA_ARCHITECTURE.md` exactly, with exhaustive deterministic tests.

## When to use
Tasks touching the `sla` module, SLA columns/tables, resolution cycles' SLA outcome, countdown
UI logic, or analytics computations that use SLA data.

## Required knowledge
`java.time` (Instant, ZonedDateTime, ZoneId, DST rules, Duration), interval arithmetic,
the lifecycle in APPLICATION_ARCHITECTURE.md §3.

## Technical standards
- Engine classes are framework-free: `BusinessTimeCalculator`, `SlaDeadlineCalculator`,
  `SlaStateEvaluator`, `SlaPolicy`/`SlaCalendar` value objects; all take `Clock` or explicit instants.
- Two primitives only: `addBusinessSeconds(start, seconds, calendar)` and `businessSecondsBetween(a, b, calendar)`; everything else composes them.
- Durations stored and computed in whole seconds (`long`).
- Boundaries: consumed == target is still within SLA; breached only when consumed > target.
- `NOT_CONFIGURED` when no active policy — never invent default durations.
- Policy versions: tracking stores the `policy_id` used; edits create new versions.
- Waiting time always recorded; pauses the clock only when `waiting_pauses_clock = true`.
- Reopen: new cycle, new tracking, full target from the policy active at reopen time.

## Project conventions
State enum: `NOT_CONFIGURED, WITHIN_SLA, APPROACHING, CRITICAL, BREACHED, RESOLVED_WITHIN_SLA, RESOLVED_OUTSIDE_SLA`.
API fields: `deadlineAt, remainingSeconds, consumedPct, state, paused, timingMode, nextWorkingTransitionAt, serverTime`.

## Allowed operations
Code and tests in the `sla` module, SLA-related application hooks in `ticket`/`resolution`
application services when listed in allowed paths, countdown components.

## Prohibited operations
Hardcoded SLA targets or company calendars; `LocalDateTime.now()`; computing SLA in SQL;
changing past tracking results retroactively when policies change; treating difficult root causes as breaches.

## Implementation guidelines
1. TDD with the mandatory test list (SLA_ARCHITECTURE.md §10) before production code.
2. Implement primitives, then deadline, then state evaluation, then persistence/scheduler.
3. Verify inverse property `businessSecondsBetween(a, addBusinessSeconds(a, s)) == s` across random inputs (fixed seed recorded).
4. Expose countdown data; client ticks locally.

## Testing requirements
Fixed-clock unit tests for every rule; DST spring-forward/fall-back in `Europe/Lisbon`; holidays;
multi-interval days; waiting pause on/off; threshold boundaries; reopen cycles; policy versioning;
scheduler IT emits events only on state change; coverage ≥ 90 % on `sla.domain`.

## Validation checklist
- [ ] Mandatory SLA test list fully implemented and green
- [ ] No hardcoded durations (grep evidence)
- [ ] Coverage gate met
- [ ] Evidence recorded

## Related plans
PLAN-002, 009, 011, 012, 016.

## Related tasks
TASK-006, 027–030, 033, 035, 042.
