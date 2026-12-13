# Project Governance — Personal IT Support Command Center

Status: ACTIVE · Governance version 1.0.0 · Established 2026-12-13

This folder is the single source of truth for how the Personal IT Support Command Center
(PITSCC) is designed, planned and built by an AI coding agent. Product requirements live in
`Doc/documento.md`; this folder turns them into architecture, plans, skills, rules and enforcement.

## 1. Permanent rules

1. **Project boundary**: every file operation happens inside the project root. No writes to parent
   folders, user-level or global configuration, or other projects.
2. **Single agent**: exactly one logical agent, `PRIMARY_PROJECT_ENGINEER`. No subagents, parallel,
   background or team agents.
3. **One task per execution**: one active task at a time, taken from `plans/TASK_REGISTRY.md`.
4. **Plan attached to skill**: every task references a plan and at least one skill in `skills/`.
5. **No Git**: the agent never runs Git, directly or indirectly. The owner handles version control.
6. **No destructive commands**: no deletion, truncation or blind overwrite of existing files.
7. **No EasyVista integration**: no API, sync, webhook or database access to EasyVista.
8. **Evidence before completion**: a task is complete only with recorded validation evidence.

## 2. Folder map

| Path | Purpose |
|---|---|
| `architecture/` | System, application, backend, frontend, database, security, SLA architecture and ADRs |
| `plans/` | Master plan, roadmap, phases, task registry, plan-to-skill mapping |
| `skills/` | Ten project skills; each task loads its assigned skill(s) first |
| `agents/` | Agent governance, restrictions, task execution rules |
| `hooks/` | Hook policies (Markdown) + executable scripts (`hooks/scripts/`) + hook tests (`hooks/tests/`) |
| `configuration/` | `settings.json` (governance source of truth) and `settings.schema.json` |
| `quality/` | Coding, testing, security standards and Definition of Done |
| `state/` | Runtime task state: `active-task.json`, `change-log.jsonl`, evidence |

## 3. Work flow

```
Owner authorizes TASK-NNN
  → agent reads AGENTS.md → task in TASK_REGISTRY.md → plan → assigned skill(s)
  → agent writes state/active-task.json (status: in_progress)
  → hooks enforce boundary, scope, command and security policies on every tool call
  → agent implements, runs required tests, records evidence in active-task.json
  → agent sets status: completed → Stop hook validates evidence and scope
  → agent updates TASK_REGISTRY.md, reports, STOPS and waits for the next authorization
```

## 4. Enforcement layers

| Layer | Mechanism | Real enforcement |
|---|---|---|
| Instructions | `AGENTS.md`, `CLAUDE.md` (imports AGENTS.md), skills, policies | No, guidance only |
| Hooks | `.claude/settings.json` → `hooks/scripts/*.ps1` (SessionStart, PreToolUse, PostToolUse, Stop) | Yes, in Claude Code sessions opened in this folder |
| Configuration | `configuration/settings.json`, read by every hook script | Yes, through hooks |
| Human review | Owner reviews diffs and commits | Yes |

Other AI tools (Codex, Cursor, etc.) only receive `AGENTS.md` guidance; these hooks do not run there.

## 5. Changing governance

Governance files are protected by the pre-execution hook. They change only through an
owner-authorized task whose `allowed_paths` include them (task IDs prefixed `GOV-`).
Decisions that change are recorded in `architecture/ARCHITECTURE_DECISIONS.md`.
