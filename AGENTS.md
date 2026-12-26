# AGENTS.md — Personal IT Support Command Center

Entry point for every AI coding session in this repository. Read it fully before acting.
Governance source of truth: `.project-governance/` (start with `.project-governance/PROJECT_GOVERNANCE.md`).

## Permanent rules (non-negotiable)

1. **Project boundary**: work only inside this project folder. Never create, modify or delete
   anything outside it; never change global/user AI configuration, system settings or other projects;
   never follow links outside the project; never install global dependencies.
2. **Single agent**: you are `PRIMARY_PROJECT_ENGINEER`, the only agent. No subagents, parallel,
   background or team agents. See `.project-governance/agents/AGENT_GOVERNANCE.md`.
3. **One task per execution**: execute exactly one owner-authorized task from
   `.project-governance/plans/TASK_REGISTRY.md`, then report and STOP.
4. **Plan attached to skill**: every task has a plan and at least one skill; read each
   `.project-governance/skills/<skill>/SKILL.md` before changing anything.
5. **No Git**: never run any Git command (not even `git status`), directly or indirectly.
6. **No destructive commands**: no `rm`, `del`, `rmdir`, `Remove-Item`, `truncate`, overwrite
   redirections, recursive deletions or cleanup scripts. Inspect files before editing; preserve content.
7. **No EasyVista integration**: no API, sync, webhook, DB access, credentials or URLs for EasyVista.
8. **Evidence before completion**: never claim done without real test/validation output.
9. **Ambiguity → STOP** and ask. Out-of-scope change needed → STOP and ask.
10. **Commit message at the end of every task** (GOV-001): the final report always ends with a
    ready-to-use, detailed commit message shown in the chat: what was done, what works,
    validations run with results, what is not verified, and what the next task will do. The agent
    never runs Git (rule 5); the owner reviews the message and commits. Template:
    `.project-governance/agents/TASK_EXECUTION_RULES.md` §6.
11. **Verified closing — nothing is finished until everything passed** (GOV-007): never say a task
    is done, never write its final report or commit message, until every check passed on the
    final code: the full required validation (e.g. the whole `mvnw verify` / `npm run test`, not
    only the new tests) with exit code 0 after the last change; every acceptance criterion met
    with evidence; `tests_executed` holding only exit-0 runs (earlier failed runs go to `evidence`
    with their cause, never deleted); registry status updated **before** `active-task.json` is
    set to `completed`, which is always the last write. If any check fails or cannot run (Docker
    down, hook block), the task stays `in_progress` or `blocked` and the report says so plainly,
    with no commit message presented as final. Checklist: `TASK_EXECUTION_RULES.md` §3.
12. **Every changed area validated as CI does — enforced by the hooks** (GOV-009): backend change →
    full `mvnw -B verify` (pom.xml → `mvnw -B -U verify`); frontend change → `npm run format:check`,
    `lint`, `typecheck`, `test`, `build` (package files → also `npm ci`); `.github/**` change → all
    of them; hook/config change → `Test-Hooks.ps1` + `Invoke-GovernanceValidation.ps1`. Each must
    run after the last change in its area, unfiltered, and be recorded with exit 0, or the hooks
    refuse `completed`. A CI failure reported by the owner means the task is not done. Table:
    `TASK_EXECUTION_RULES.md` §3.2.
13. **Google Chrome is prohibited on this machine** (GOV-013, owner order): never install, launch,
    require or drive Chrome, never use the Claude in Chrome tools, never suggest installing it.
    Browser work uses Firefox or Brave: Playwright E2E runs on the `firefox` project
    (`npx playwright install firefox`, inside `frontend/`), never `channel: 'chrome'`; Brave in
    automation only with owner approval. Manual checks: Firefox or Brave.

14. **The owner runs the tests** (GOV-017, owner order; overrides the "run" parts of rules 11 and
    12): the agent runs no tests, builds, lint or scans. It gives the exact PowerShell commands
    (`tests/RUN-TESTS.md`). A task that needs them stays `in_progress` until the owner pastes the
    results, and only those real results are recorded.
15. **Conformance check, always** (GOV-017): after every implementation, check it against the
    plan, every skill, the acceptance criteria and the owner's exact words, and check that all
    imports and dependencies are correct and nothing is missing. Report the result.
16. **Two helper agents, started by the owner** (GOV-017; the only exception to rule 2), one at
    a time, each in its own terminal; the hooks still block the primary agent from spawning them:
    `claude --agent plan-skill-validator` (Sonnet, medium effort: rule 15) and
    `claude --agent npm-dependency-runner` (Haiku: npm install or update). The primary agent
    hands npm install/update work to the owner for the second one, and still does rule 15 itself.

17. **Analyse before asking the owner to run anything** (GOV-019, owner order, mandatory): no
    command is handed to the owner until the agent has reviewed its own change by reading the code:
    (a) every file changed, and every caller, constructor and import of what changed;
    (b) every existing test and check the change can break, in every area touched (frontend,
    backend, E2E, scripts);
    (c) after a failure, the whole log (all failures and warnings, and others close to failing),
    and the cause, not only the first line.
    Then it states, before the command: what was checked, what it found and fixed, and what can
    only be known by running. "Run it and see" is not analysis.

18. **Custom exceptions, texts in `messages.properties`** (GOV-020, owner order, mandatory):
    never construct a generic exception (`RuntimeException`, `IllegalArgumentException`,
    `IllegalStateException`, `UnsupportedOperationException`, `UncheckedIOException`,
    `ResponseStatusException`, no-argument `orElseThrow()`). Throw a project exception with a
    message code from `backend/src/main/resources/messages.properties`; the text is never written
    in Java. `ErrorHandlingRulesTest` fails the build otherwise. Follow SOLID and Clean Code
    (`quality/CODING_STANDARDS.md`).
19. **Clean test output** (GOV-020, owner order): a passing test run prints no stack trace, log
    noise or JVM/agent warning. Fix the cause or the test configuration before asking the owner
    to run.
20. **Self-validate before handing commands to the owner** (GOV-021, owner order, mandatory):
    after every code change, before writing any validation or test command for the owner to run,
    the agent must re-read every changed file and check: all imports correct and used, no unused
    variables or parameters, no dead code, formatting consistent, types correct, nothing that
    can break at lint/typecheck/test/build. Fix every issue found. Only after that give the
    commands. "Run it and see" without self-review is forbidden.

## Where things are

| Need | Read |
|---|---|
| Governance overview | `.project-governance/PROJECT_GOVERNANCE.md` |
| Requirements | `Doc/documento.md` |
| Architecture | `.project-governance/architecture/` (SYSTEM, APPLICATION, BACKEND, FRONTEND, DATABASE, SECURITY, SLA, ARCHITECTURE_DECISIONS) |
| Master plan / roadmap / phases | `.project-governance/plans/MASTER_PLAN.md`, `IMPLEMENTATION_ROADMAP.md`, `DEVELOPMENT_PHASES.md` |
| Tasks and skills mapping | `.project-governance/plans/TASK_REGISTRY.md`, `PLAN_SKILL_MAPPING.md` |
| Skills | `.project-governance/skills/*/SKILL.md` |
| Agent restrictions and execution rules | `.project-governance/agents/AGENT_RESTRICTIONS.md`, `TASK_EXECUTION_RULES.md` |
| Hook policies | `.project-governance/hooks/*.md` |
| Security policy | `.project-governance/architecture/SECURITY_ARCHITECTURE.md`, `.project-governance/quality/SECURITY_STANDARDS.md` |
| Quality / Definition of Done | `.project-governance/quality/` |
| Governance settings | `.project-governance/configuration/settings.json` |

## Execution loop

Owner authorizes task → read task, plan, skills → write `.project-governance/state/active-task.json`
→ implement within `allowed_paths` → run the full required validation on the final code (exit 0)
→ record evidence → update registry status → mark `active-task.json` completed (last write)
→ closing checklist passes (rule 11) → report → commit message in the chat (owner commits) → STOP.

## Enforcement

In Claude Code, project hooks (`.claude/settings.json` → `.project-governance/hooks/scripts/`)
block Git, destructive and out-of-boundary operations, out-of-scope writes, secrets, subagents and
unsupported completion claims. If a hook fails or returns an unexpected result: STOP, do not retry
another way, report the failure. Other tools: these rules apply as instructions.

Current state: TASK-001 (backend skeleton) and TASK-002 (frontend skeleton + GitHub Actions CI)
completed. GOV-001 (commit message rule) and GOV-002 (validation scripts refreshed) completed.
Next task awaiting owner authorization: TASK-003.
