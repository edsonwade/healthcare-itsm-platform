# Task Execution Rules

## 1. One task per execution

1. Read the assigned task in `plans/TASK_REGISTRY.md` and its plan in `plans/DEVELOPMENT_PHASES.md`.
2. Read every associated `skills/<name>/SKILL.md`.
3. Understand scope; list the permitted files (`allowed_paths`) and prohibited ones.
4. Activate the task (§2).
5. Execute only that task.
6. Validate (tests, lint, checks required by the skill and the task).
7. Record evidence and complete the task (§3).
8. Update the task's `status` in `TASK_REGISTRY.md`.
9. Report (§5) and STOP. Wait for the owner to authorize the next task.

Never execute multiple unrelated tasks in one execution. Never expand scope without explicit
authorization from the owner.

## 2. Activation: `.project-governance/state/active-task.json`

Created by the agent only after the owner authorizes the task. Must validate against
`configuration/active-task.schema.json`. Example:

```json
{
  "task_id": "TASK-001",
  "plan_id": "PLAN-001",
  "title": "Create backend Maven skeleton",
  "skills": ["java-springboot", "security"],
  "authorized_by": "owner",
  "authorized_at": "2026-12-14T09:00:00Z",
  "status": "in_progress",
  "allowed_paths": ["backend/**"],
  "prohibited_paths": ["frontend/**", "infrastructure/**", "backend/src/main/resources/db/**"],
  "overwrite_allowed": [],
  "acceptance_criteria": [
    { "id": "AC-1", "text": "./mvnw verify passes on Java 21", "met": false, "evidence": "" }
  ],
  "tests_executed": [],
  "evidence": [],
  "blockers": []
}
```

The pre-execution hook reads this file before every write/command and verifies: task exists in
the registry with the same plan, skills exist, status is `in_progress`, and the target path is
inside `allowed_paths` and outside prohibited/protected paths. With no active task only
`state/` files may be written.

The registry status line (`status: pending` → `in_progress`/`completed`) of the active task may
be updated; the hook allows `plans/TASK_REGISTRY.md` edits only while a task is active and only
through Edit (no full rewrite).

## 3. Completion

Set `"status": "completed"` only when:
- every acceptance criterion has `"met": true` and non-empty `"evidence"`;
- `tests_executed` lists each command with `exit_code` 0 and counts, e.g.
  `{ "command": "./mvnw verify", "exit_code": 0, "summary": "Tests run: 42, Failures: 0, Errors: 0, Skipped: 0", "executed_at": "..." }`;
- `evidence` contains at least one entry;
- every file in `state/change-log.jsonl` for this task is inside `allowed_paths`.

The Stop hook (`validate-task-completion.ps1`) checks all of this and blocks the session from
finishing while the claim is unsupported. A task that cannot meet its criteria is set to `blocked`
with `blockers` filled — never `completed`.

After completion, the agent renames nothing and deletes nothing: the next activation overwrites
`active-task.json` only after the owner authorizes the next task (the file is listed as
overwrite-allowed state).

## 4. Governance tasks (`GOV-NNN`)

Changes to `.project-governance/**` (other than `state/`), `AGENTS.md`, `CLAUDE.md`, `.claude/**`
or `.gitignore` require a task with ID `GOV-NNN` authorized by the owner, listing those paths in
`allowed_paths`. GOV tasks reference skill `project-documentation` (and others if relevant) and
are appended to `TASK_REGISTRY.md` under "Governance tasks".

## 5. Report format (end of every task)

```
Task: TASK-NNN — <title>        Plan: PLAN-NNN      Skills: <list>
Status: completed | blocked
Files changed: <project-relative paths>
Acceptance criteria: AC-1 ✓ <evidence> ...
Tests executed: <command> → exit <code>, <summary>
Deviations / decisions: <none | description + ADR>
Blockers / questions: <none | list>
Next suggested task (not started): TASK-NNN
```
