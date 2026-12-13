# Definition of Done

A task is **done** only when every item below is true and evidenced in
`state/active-task.json`. The Stop hook verifies the evidence-related items automatically.

## Scope
- [ ] Only files inside the task's `allowed_paths` changed (change log verified by hook)
- [ ] No protected/prohibited paths touched; no files deleted
- [ ] No Git commands executed; no destructive commands executed
- [ ] No unrelated refactoring; no requirement silently changed

## Architecture and skill compliance
- [ ] Every assigned skill was read and its validation checklist satisfied
- [ ] Layering and module rules respected (ArchUnit green once available)
- [ ] New dependencies covered by an Accepted ADR
- [ ] No EasyVista connectivity introduced

## Quality
- [ ] Code follows `CODING_STANDARDS.md`
- [ ] Tests written per `TESTING_STANDARDS.md` for the change
- [ ] Full relevant suites executed with zero failures (backend `./mvnw verify`, frontend `npm run lint && npm run typecheck && npm run test`)
- [ ] Database tasks: paired migrations + vendor ITs as required by the plan
- [ ] Security standards respected; secret scan clean

## Evidence and reporting
- [ ] Each acceptance criterion `met: true` with evidence
- [ ] `tests_executed` entries with real exit codes and counts
- [ ] Task report produced (format in `agents/TASK_EXECUTION_RULES.md` §5)
- [ ] `TASK_REGISTRY.md` status updated
- [ ] Agent stopped and waits for the next authorization
