# SLA Architecture

The SLA engine is a pure-Java domain component in the `sla` module (ADR-009). It never assumes
company SLA values: **every target is configured by the owner**. Until a policy exists for a
priority, tickets of that priority show SLA state `NOT_CONFIGURED`.

## 1. Priorities

| Code | Level | Default color token | Default ordering weight |
|---|---|---|---|
| P1 | Critical | `--priority-p1` (red) | 1 |
| P2 | High | `--priority-p2` (orange) | 2 |
| P3 | Medium | `--priority-p3` (amber) | 3 |
| P4 | Low | `--priority-p4` (blue) | 4 |
| P5 | Very Low | `--priority-p5` (slate) | 5 |

Stored in `ticket_priorities` (code, label, level, color token, sort order). Codes are fixed;
labels/colors editable.

## 2. Configurable SLA policy (`sla_policies`)

| Field | Meaning |
|---|---|
| `priority_id` | Priority the policy applies to |
| `calendar_id` | Business calendar used in BUSINESS mode |
| `timing_mode` | `CALENDAR` (all elapsed time) or `BUSINESS` (working hours only) |
| `target_response_seconds` | Target time from creation to first response (first move out of NEW) |
| `target_resolution_seconds` | Target time from cycle start to resolution |
| `waiting_pauses_clock` | If true, time in `WAITING` does not consume SLA |
| `warning_pct` | % of target consumed that turns state to APPROACHING (e.g. 75) |
| `critical_pct` | % of target consumed that turns state to CRITICAL (e.g. 90) |
| `escalation_thresholds` | Ordered list of % thresholds that emit escalation notifications (in-app only) |
| `effective_from` / `is_active` | Versioning; a ticket keeps the policy version active at its cycle start |

Policy changes are versioned (new row), never edited in place once used by a tracking record.

## 3. Business calendars

- `sla_calendars`: name, `zone_id` (IANA), `is_default`.
- `sla_calendar_working_hours`: day_of_week (1–7), start_time, end_time (multiple intervals per day allowed, e.g. 09:00–13:00, 14:00–18:00; must not overlap).
- `sla_calendar_holidays`: date, description, `is_recurring_yearly`.
- Calculations convert instants to the calendar zone, handle DST transitions via `ZonedDateTime`.

## 4. Tracking model (`sla_tracking`, one row per resolution cycle)

`cycle_started_at`, `first_response_at`, `investigation_started_at`, `resolved_at`,
`deadline_at` (resolution), `response_deadline_at`, `consumed_seconds`, `waiting_seconds`,
`paused_since` (non-null while paused), `breached_at`, `sla_state`, `policy_id` (version used),
`last_evaluated_at`.

## 5. Algorithms

**Deadline computation**
- CALENDAR: `deadline = cycleStart + target`.
- BUSINESS: walk forward from `cycleStart` through working intervals of the calendar, skipping
  non-working days and holidays, consuming `target` seconds; result is the instant where the
  remaining target reaches zero. Implemented as `BusinessTimeCalculator.addBusinessSeconds(start, seconds, calendar)`.

**Consumed time** = business (or calendar) seconds between `cycleStart` and `now` (or `resolvedAt`),
minus waiting intervals when `waiting_pauses_clock = true`.
`BusinessTimeCalculator.businessSecondsBetween(a, b, calendar)` is the single primitive.

**Pausing**: entering WAITING with `waiting_pauses_clock` sets `paused_since`; leaving WAITING
adds the interval to `waiting_seconds` and **re-computes `deadline_at`** by extending it with the
paused business time. Waiting time is always recorded, even when it does not pause the clock.

**Remaining time** = `target − consumed` (may be negative = overdue amount).

**State evaluation** (`SlaStateEvaluator`, pure function of tracking + policy + now):

| Condition | State |
|---|---|
| no active policy | `NOT_CONFIGURED` |
| resolved and `consumed ≤ target` | `RESOLVED_WITHIN_SLA` |
| resolved and `consumed > target` | `RESOLVED_OUTSIDE_SLA` |
| open and `consumed > target` | `BREACHED` (sets `breached_at` once) |
| open and `consumed ≥ critical_pct` | `CRITICAL` |
| open and `consumed ≥ warning_pct` | `APPROACHING` |
| otherwise | `WITHIN_SLA` |
| paused (in WAITING with pause rule) | state frozen; `paused` flag exposed to UI |

## 6. Live countdown

- API returns `deadlineAt`, `remainingSeconds`, `consumedPct`, `state`, `paused`, `timingMode`,
  `serverTime`.
- CALENDAR mode: client counts down against `deadlineAt` corrected by `serverTime` offset.
- BUSINESS mode: client counts down only while inside a working interval; the API also returns
  `nextWorkingTransitionAt` so the client knows when to stop/resume ticking without recalculating
  the calendar. The server scheduler (every minute, configurable) emits SSE on state changes, and
  the client refetches on every SSE event, focus and every 5 minutes.

## 7. Reopening and cycles

Reopening starts a **new cycle with a new tracking row and a full new target** using the active
policy at reopen time. Previous cycles keep their final SLA outcome (shown on the reopened page as
"previous SLA performance"). Analytics count each cycle's outcome separately and also report a
per-ticket aggregate.

## 8. Resolution time and time tracking

- Total ticket lifetime: `received_at` (or created) → last resolution (or now).
- Resolution duration per cycle: `cycle_started_at` → `resolved_at` (calendar and business values both stored).
- Active working time: sum of investigation session intervals (start/pause/stop).
- Time per Kanban stage: `ticket_time_entries` intervals per status.
- Waiting time: sum of WAITING intervals.
- "Elapsed resolution time" vs "actual working time" are always displayed as separate figures.

## 9. Performance calculations (used by analytics module)

- SLA compliance % = cycles resolved within SLA / cycles resolved (per period, per priority).
- Average SLA consumption = mean(consumed / target) over resolved cycles.
- Breach count, approaching count = current open cycles in those states.
- Performance score (configurable, explainable, ADR-016):
  `score = Σ wᵢ · componentᵢ` with components normalized 0–100:
  SLA compliance (priority-weighted: P1 = 5 … P5 = 1 configurable), resolution-time index
  (median resolution vs the policy target, capped), quality (100 − reopen rate penalty),
  effectiveness (first-time resolution rate), workload factor (resolved volume vs period baseline).
  Weights stored in `performance_score_config`, must sum to 1.0, shown in the UI breakdown.
  Breaches lower the SLA component of the period in which the breach happened, so the trend line
  declines when breaches accumulate and rises when tickets are consistently resolved within SLA.
  Root-cause difficulty does not lower the score by itself: quality is measured by reopen and
  first-time resolution, productivity by volume and time, compliance by SLA. They are reported
  separately and combined only in the overall score.

## 10. Mandatory tests

Unit tests (with fixed `Clock`) for: deadline in CALENDAR and BUSINESS modes, overnight and
weekend spans, holidays, DST changes, multiple working intervals per day, waiting pause on/off,
pause across non-working time, breach detection boundary (exactly at target), state thresholds,
reopen creating new cycle targets, policy versioning, resolution duration, score calculation and
trend direction. Property-based checks: `businessSecondsBetween(a, addBusinessSeconds(a, s)) == s`.
