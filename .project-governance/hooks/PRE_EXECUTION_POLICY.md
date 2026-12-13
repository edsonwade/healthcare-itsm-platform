# Pre-Execution Policy

Implemented by `scripts/pre-tool-use.ps1` (PreToolUse). Runs before every shell command, file
modification, agent tool and governance-bypassing MCP tool.

## 1. Checks before every operation

| # | Check | Result on failure |
|---|---|---|
| 1 | Project root verified (markers + `CLAUDE_PROJECT_DIR` equality) | Block |
| 2 | `settings.json` valid against schema | Block |
| 3 | Tool not in `agent_policy.blocked_tools` / `blocked_tool_patterns` (subagents, worktrees, sessions, Desktop Commander/windows-mcp write & exec tools) | Block |
| 4 | Working directory inside project | Block |
| 5 | Resolved destination inside project, no `.git/`, no escaping symlink/junction | Block |
| 6 | Active task present, schema-valid, `in_progress`, registered with the same plan, ≤ 1 task in progress | Block (only `state/` writable without a task; read-only commands allowed) |
| 7 | Task has ≥ 1 skill and every `skills/<name>/SKILL.md` exists | Block |
| 8 | Destination in task `allowed_paths`, not in `prohibited_paths` or protected paths (unless GOV task) | Block |
| 9 | Command classification (see `VALIDATION_POLICY.md` §1) | Block |
| 10 | Content security scan (secrets, EasyVista connectivity, size) | Block |

## 2. File modification rules

- `Write` on an existing file is a full overwrite → blocked unless the path is in the task's
  `overwrite_allowed` or under `state/`. Use `Edit` after reading the file.
- `TASK_REGISTRY.md` may be edited (status line) only with `Edit` while a task is active.
- Symbolic links/junctions in the path are rejected unless they resolve inside the project.
- Nothing is ever deleted by the agent; there is no delete path in the policy.

## 3. Command rules (summary)

Rejected: any Git invocation (direct, via wrappers, variables, substitutions), deletion and
truncation commands, overwrite redirections, copy/move/rename commands, global installs,
outbound network tools and URLs (except localhost), registry/system changes, process control,
dynamic execution (`iex`, `Start-Process`, encoded commands), unapproved scripts, absolute or
`..` paths outside the project, `~`/`$HOME`/`$env:`/`%VAR%` paths, and any executable not listed
in `command_policy` (conservative rejection).
