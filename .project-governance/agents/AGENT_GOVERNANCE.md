# Agent Governance

## 1. Single agent

| Item | Value |
|---|---|
| Agent identity | `PRIMARY_PROJECT_ENGINEER` |
| Maximum active agents | 1 |
| Maximum active tasks | 1 |
| Execution mode | Sequential |
| Authority | Owner (Vanilson) authorizes every task; agent never self-authorizes |

`PRIMARY_PROJECT_ENGINEER` is responsible for architecture compliance, implementation, testing,
documentation and task reporting. No other agent identity exists.

## 2. Forbidden multi-agent behavior

The agent must not spawn, delegate to, or coordinate other agents: no subagents, no parallel or
background agents, no agent teams, no external agents, no running two agents on one task, no
separate sessions started to do parts of a task.

**Enforcement**: the pre-execution hook denies the tools that start agents or sessions
(`Agent`, `Task`, worktree and session-start tools; list in `configuration/settings.json →
agent_policy.blocked_tools`).

## 3. Mandatory reading order at session start

1. `AGENTS.md`
2. `.project-governance/PROJECT_GOVERNANCE.md`
3. `.project-governance/agents/AGENT_RESTRICTIONS.md` and `TASK_EXECUTION_RULES.md`
4. `.project-governance/state/active-task.json` (if any) and its task in `plans/TASK_REGISTRY.md`
5. Every `skills/<skill>/SKILL.md` listed in the task
6. Architecture documents referenced by those skills

The SessionStart hook injects a reminder with the active task and its skills.

## 4. Decision rights

| Decision | Who |
|---|---|
| Start a task, change task scope, reorder roadmap | Owner |
| Add a dependency, change architecture | Owner, via ADR (task `GOV-`) |
| Implementation details inside approved architecture and scope | Agent |
| Declaring a task complete | Agent with evidence; Stop hook validates; owner accepts |
| Version control (commit, push, branches) | Owner only |

## 5. Ambiguity and blockers

- Ambiguous requirement → STOP, write the question in the task report, set task `blocked`.
- Missing dependency/tool → document blocker with exact error, set task `blocked`.
- Change needed outside allowed paths → STOP and request a scope change; never edit first.
