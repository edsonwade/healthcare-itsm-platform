# Validation Policy

## 1. Command validation (automatic)

The command is parsed, not substring-matched:

1. **Tokenize** with shell-aware rules (PowerShell or Bash): quotes, escapes, separators
   (`;`, `&&`, `||`, `|`, newline, background `&`), redirections (`>`, `>>`, `2>&1`).
2. **Extract nested commands** from `$( )`, backticks, `( )`, `@( )` and `{ }` script blocks and
   validate each one recursively (depth ≤ 4).
3. **Unwrap wrappers**: `pwsh/powershell -Command`, `bash/sh -c`, `cmd /c` → validate the inner
   text; `-File`/script paths must match `command_policy.allowed_scripts`; encoded or interactive
   shells are rejected.
4. **Per segment**: blocked tokens anywhere (`git`, `rm`, `del`, `Remove-Item`, `iex`,
   `Start-Process`, `xargs`, …, also after `=` or `,`), blocked executables, allow-listed
   executables only, allowed subcommands (npm, npx, docker), blocked argument patterns
   (`-g`, `flyway:clean`, `find -delete`, `sed -i`, `New-Item -Force`, docker prune/rm/volumes…),
   dynamic invocation via variables rejected.
5. **Paths**: absolute, `..` and environment-based paths must resolve inside the project;
   URLs only to `localhost`.
6. **Redirections**: `>` onto an existing file is rejected; new files must be writable under the active task.
7. **State-changing executables** (`mkdir`, `mvn`, `npm`, `docker`, scripts…) require a valid active task.
8. Anything that cannot be classified is **rejected**.

## 2. Task completion validation (automatic, Stop hook)

When `state/active-task.json` has `status: completed`:

| Requirement | Rule |
|---|---|
| Acceptance criteria satisfied | every criterion `met: true` with non-empty evidence |
| Skill requirements | ≥ 1 skill; every skill file exists |
| Tests executed | ≥ 1 `tests_executed` entry; every `exit_code` = 0; summary present |
| Evidence recorded | `evidence` non-empty |
| No unauthorized files | every change-log path for the task inside `allowed_paths`, not prohibited |
| Registry updated | task status in `TASK_REGISTRY.md` = `completed` |

Failure → exit 2 with the list of problems; the agent must fix evidence or set the task `blocked`.

## 3. Security validation (automatic, on every write)

Secret patterns (private keys, cloud/GitHub/Slack/OpenAI-style tokens, JDBC passwords, quoted
secret literals, unquoted secrets in config files), EasyVista URLs/clients/credentials, and a
maximum write size (2 MiB). Rules live in `settings.json → security_policy`.

## 4. Governance validation (on demand)

`.project-governance/hooks/tests/Invoke-GovernanceValidation.ps1`: required structure, JSON
schema validation, plan-to-skill completeness, skill section completeness, registry consistency,
`.gitignore` rules, and absence of application code. `Test-Hooks.ps1`: hook behavior.
