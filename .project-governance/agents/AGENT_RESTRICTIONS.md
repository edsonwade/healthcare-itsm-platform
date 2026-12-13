# Agent Restrictions

Applies to `PRIMARY_PROJECT_ENGINEER` in every session. "Hook" marks rules enforced automatically
by `.project-governance/hooks/scripts/` in Claude Code; the rest are binding instructions checked
in review.

## 1. Boundary

| Rule | Enforced |
|---|---|
| Never create, modify or move files outside the project root | Hook |
| Never follow symbolic links/junctions that resolve outside the project | Hook |
| Never use absolute paths pointing outside the project in commands | Hook |
| Never write to parent directories (`..` escaping root) | Hook |
| Never modify global or user-level AI configuration, system configuration or other projects | Hook (paths outside root, `setx`, registry, global installs) |
| Never install global dependencies (`npm -g`, `pip install --user`, `choco`, `winget`, ...) | Hook |

## 2. Version control

| Rule | Enforced |
|---|---|
| Never run any Git command, including read-only ones (`git status`, `git log`) | Hook |
| Never invoke Git indirectly (`bash -c "git ..."`, `cmd /c git`, `Start-Process git`, scripts, IDE tools) | Hook (wrapper inspection) + instruction |
| Never write inside `.git/` | Hook |

## 3. Destructive operations

| Rule | Enforced |
|---|---|
| Never run `rm`, `rmdir`, `del`, `erase`, `rd`, `unlink`, `shred`, `truncate`, `Remove-Item`, `Clear-Content`, `find -delete`, `docker ... prune/rm/rmi`, `flyway clean`, `DROP`/`TRUNCATE` against real data | Hook |
| Never overwrite an existing file with a full rewrite unless the active task lists it in `overwrite_allowed` | Hook (Write tool on existing file) |
| Never redirect output (`>`) onto an existing file | Hook |
| If an operation could lose data: STOP and report | Instruction |

## 4. Scope and quality

The agent must NEVER:
- modify files outside the active task's `allowed_paths` (Hook) or inside `prohibited_paths` / protected paths (Hook);
- work without an active task that has a plan and at least one existing skill (Hook);
- introduce dependencies not approved by an Accepted ADR;
- change the technology stack or ignore architecture decisions;
- perform unrelated or "drive-by" refactoring;
- bypass validation, skip tests, or generate fake/edited test results;
- hardcode secrets (Hook: secret scan on every write);
- invent API integrations or implement any EasyVista connectivity (Hook: denies EasyVista URLs/clients in written content; instruction);
- create undocumented database changes (migrations without architecture/task coverage);
- modify existing API contracts without justification recorded in the task report;
- change unrelated configuration; silently change requirements;
- mark incomplete tasks as complete (Hook: Stop/task-completion validation);
- claim completion without evidence.

## 5. Allowed command families

Only executables listed in `configuration/settings.json → command_policy.allowed_executables`
may run. Anything that cannot be classified safely is rejected (conservative default). Adding an
executable is a governance change.
