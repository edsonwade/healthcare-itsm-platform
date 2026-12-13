# Hooks Policy

## 1. Environment capability (inspected 2026-12-13)

| Item | Finding |
|---|---|
| AI environment | Claude Code 2.1.289 (`claude.exe`), Windows 11, PowerShell 7.7.1 (`pwsh`) |
| Hook configuration | Project-local `.claude/settings.json`, key `hooks` → event → matcher group → `{ "type": "command", "command", "args", "timeout" }` (exec form with `args`, no shell) |
| Events used | `SessionStart`, `PreToolUse`, `PostToolUse`, `Stop` |
| Blocking semantics | Exit code 2 blocks (`PreToolUse`: tool call; `Stop`: agent keeps working) and stderr is returned to the agent. Exit 0 = no objection. Other exit codes are **non-blocking** |
| `onFailure: "block"` | Exists only from Claude Code 2.1.295; **not available** in the installed 2.1.289, so it is not used |
| Path placeholder | `${CLAUDE_PROJECT_DIR}` substituted in `args` |
| Reload | Hook edits are picked up by Claude Code's settings watcher |

Hooks do not exist for other AI tools (Codex, Cursor, Copilot); there the rules in `AGENTS.md` are
instructions only.

## 2. Hook map

| Policy | Event / matcher | Script | Blocking |
|---|---|---|---|
| Pre-execution + command validation + security | `PreToolUse` `Bash\|PowerShell` | `scripts/pre-tool-use.ps1` | Yes (exit 2) |
| Pre-execution + file modification + security | `PreToolUse` `Write\|Edit\|MultiEdit\|NotebookEdit` | `scripts/pre-tool-use.ps1` | Yes |
| Single agent (no subagents/worktrees/sessions) | `PreToolUse` `Agent\|Task\|EnterWorktree\|ExitWorktree` and MCP session tools | `scripts/pre-tool-use.ps1` | Yes |
| Governance bypass tools | `PreToolUse` `mcp__Desktop_Commander__.*`, `mcp__windows-mcp__.*`, `mcp__ccd_session.*` | `scripts/pre-tool-use.ps1` | Yes (write/exec tools of those servers) |
| Post-execution (change log) | `PostToolUse` same tool matchers | `scripts/post-tool-use.ps1` | Reports violation (exit 2 feedback; action already happened) |
| Task completion | `Stop` | `scripts/stop-validate-task.ps1` | Yes (prevents finishing with an unsupported completion claim) |
| Session context | `SessionStart` | `scripts/session-start.ps1` | No (injects rules and active task) |

Shared logic: `scripts/lib/Governance.psm1`. All rules are read from
`configuration/settings.json` (validated against `settings.schema.json` on every hook call).

## 3. Fail-safe

- Every script wraps its logic in `try/catch`; any exception → exit 2 with the error (blocked).
- Invalid `settings.json` or `active-task.json` (schema failure) → blocked.
- Project root mismatch (`CLAUDE_PROJECT_DIR` ≠ governance root) → blocked.
- **Known gap**: if `pwsh` itself cannot start, Claude Code treats the failed hook as non-blocking
  (no `onFailure: block` in 2.1.289). Mitigation: `AGENTS.md` instructs the agent to STOP when a
  hook fails or returns an unexpected result; upgrade to Claude Code ≥ 2.1.295 and add
  `"onFailure": "block"` through a GOV task.

## 4. Verification

`pwsh -NoProfile -File .project-governance/hooks/tests/Test-Hooks.ps1` runs 84 scenarios against
the real scripts in a sandbox copy (`state/test-sandbox/`). `Invoke-GovernanceValidation.ps1`
checks structure, schemas and plan-to-skill consistency. Both must pass after any hook change.

## 5. Changing hooks

Hooks, settings and their adapter are protected paths. Changes require an owner-authorized
`GOV-` task, followed by both verification scripts.
