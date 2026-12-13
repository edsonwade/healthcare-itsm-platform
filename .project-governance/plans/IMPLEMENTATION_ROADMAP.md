# Implementation Roadmap

Strictly sequential (single agent, one active task). Order respects task dependencies in
`TASK_REGISTRY.md`. Plan numbering follows the requested phase list; execution order differs
where a phase depends on later data (Dashboard is built after Analytics; Kanban SSE before SLA scheduler).

## Milestones

| Milestone | Tasks (in order) | Outcome |
|---|---|---|
| M0 Governance | — | This framework (done 2026-12-13) |
| M1 Foundation | TASK-001 → 002 → 003 | Skeleton runs in Docker |
| M2 Schema | TASK-004 → 005 → 006 → 007 | Full schema on PG + Oracle |
| M3 Platform | TASK-008 → 009 → 010 → 011 → 012 → 013 | Kernel, errors, architecture tests, security, audit |
| M4 UI foundation | TASK-014 → 015 → 016 | Design system, shell, login |
| M5 Tickets | TASK-019 → 020 → 021 → 022 → 023 | Ticket CRUD + lifecycle usable |
| M6 Real time + SLA | TASK-024 → 027 → 028 → 029 → 030 → 025 → 026 | Kanban with live SLA countdowns |
| M7 Work history | TASK-031 → 032 → 033 → 034 → 035 → 036 | Investigations, resolutions, reopened page |
| M8 Knowledge | TASK-037 → 038 → 039 → 040 → 041 | KB, search, similar tickets |
| M9 Insights | TASK-042 → 043 → 044 → 017 → 018 | Performance analytics and dashboard |
| M10 Data exchange | TASK-045 → 046 | CSV/Excel import and export |
| M11 Quality | TASK-047 → 048 | E2E, Oracle run, scans, coverage |
| M12 Release | TASK-049 → 050 | Demo data, deployment, docs |

## Gates

- After each milestone the agent reports and the owner reviews before the next milestone starts.
- M2, M8 and M11 require Oracle integration evidence.
- M6 requires the complete SLA mandatory test list (SLA_ARCHITECTURE.md §10).
- Any change of order is a governance change (task `GOV-` authorized by the owner).
