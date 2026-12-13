# Post-Execution Policy

## 1. After every tool call (automatic — `scripts/post-tool-use.ps1`)

- Append `{ts, task_id, tool, path | command}` to `.project-governance/state/change-log.jsonl`.
- If a modified path is outside the project, record `violation` and return exit 2 so the agent
  stops and reports (the action already happened; PostToolUse cannot undo it).
- Hook failure → exit 2 with message (fail-safe: agent must stop and report).

## 2. After every task (agent procedure, checked by the Stop hook)

1. **Verify changed files**: compare `change-log.jsonl` entries for the task with `allowed_paths`.
2. **Verify task scope**: no prohibited/protected paths, no unrelated changes.
3. **Run permitted validation**: commands required by the task and its skills
   (`./mvnw verify`, `npm run lint`, `npm run typecheck`, `npm run test`, Oracle IT profile when required).
4. **Check formatting**: Spotless/Prettier/ESLint where configured.
5. **Check tests**: zero failures, zero unexplained skips.
6. **Check architecture constraints**: ArchUnit suite (from TASK-010), skill checklists.
7. **Record validation results** in `state/active-task.json` (`tests_executed`, `evidence`, criteria).
8. **Update task status** in `active-task.json` and `TASK_REGISTRY.md`.

The Stop hook (`scripts/stop-validate-task.ps1`) re-checks items 1, 2, 7 and 8 automatically
whenever the task is marked `completed` (see `VALIDATION_POLICY.md` §2).
