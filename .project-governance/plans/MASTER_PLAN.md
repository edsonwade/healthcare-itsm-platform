# Master Development Plan

Product: Personal IT Support Command Center (requirements: `Doc/documento.md`).
Executor: `PRIMARY_PROJECT_ENGINEER` (single agent, one task at a time).

## 1. Goal

Deliver a complete, tested, documented application that answers, at any moment, the 11 questions
of `Doc/documento.md` §8 (what am I investigating, what is resolved/reopened, SLA remaining time,
breaches, resolution durations, SLA compliance %, performance trend, have I seen this before,
previous root cause, previous solution), with zero dependency on EasyVista.

## 2. Principles

1. Architecture first: code follows `../architecture/*`; deviations require an ADR first.
2. Vertical slices after the foundation: backend domain → API → UI → tests per capability.
3. Database changes only through paired PostgreSQL + Oracle Flyway migrations.
4. Every task: one plan, at least one skill, explicit allowed paths, acceptance criteria, evidence.
5. No feature ships without its tests; SLA and scoring logic ship with exhaustive tests.
6. The owner authorizes each task; the agent never starts the next task by itself.

## 3. Plans

| Plan | Phase | Tasks | Primary skills |
|---|---|---|---|
| PLAN-001 | Project foundation and infrastructure | TASK-001..003 | java-springboot, react-typescript, project-documentation, security |
| PLAN-002 | Database architecture and migrations | TASK-004..007 | database-design, postgresql, oracle |
| PLAN-003 | Backend foundation | TASK-008..010 | java-springboot, testing-quality |
| PLAN-004 | Authentication and security | TASK-011..013 | security, java-springboot |
| PLAN-005 | Frontend foundation and design system | TASK-014..016 | react-typescript, enterprise-ui-ux |
| PLAN-006 | Dashboard | TASK-017..018 | java-springboot, react-typescript, enterprise-ui-ux |
| PLAN-007 | Ticket management | TASK-019..023 | java-springboot, database-design, react-typescript, security |
| PLAN-008 | Kanban and real-time tracking | TASK-024..026 | react-typescript, enterprise-ui-ux, java-springboot |
| PLAN-009 | SLA engine | TASK-027..030 | sla-engine, java-springboot, testing-quality |
| PLAN-010 | Investigation management | TASK-031..032 | java-springboot, react-typescript |
| PLAN-011 | Resolution history | TASK-033..034 | java-springboot, sla-engine, database-design |
| PLAN-012 | Reopened ticket management | TASK-035..036 | java-springboot, react-typescript, sla-engine |
| PLAN-013 | Knowledge base | TASK-037..038 | java-springboot, postgresql, oracle, react-typescript |
| PLAN-014 | Advanced search | TASK-039..040 | java-springboot, postgresql, oracle, react-typescript |
| PLAN-015 | Similar ticket detection | TASK-041 | java-springboot, postgresql, oracle, react-typescript |
| PLAN-016 | Performance analytics | TASK-042..044 | sla-engine, java-springboot, react-typescript |
| PLAN-017 | Reporting, imports and exports | TASK-045..046 | java-springboot, security, react-typescript |
| PLAN-018 | Testing and quality assurance | TASK-047..048 | testing-quality, security, oracle |
| PLAN-019 | Deployment and documentation | TASK-049..050 | project-documentation, security, database-design |

Full phase definitions: `DEVELOPMENT_PHASES.md`. Execution order: `IMPLEMENTATION_ROADMAP.md`.
Task details: `TASK_REGISTRY.md`. Skill mapping: `PLAN_SKILL_MAPPING.md`.

## 4. Requirement traceability

| `Doc/documento.md` section | Plans |
|---|---|
| §3.1 Dashboard | PLAN-006 |
| §3.2 Ticket management, §3.4 Lifecycle | PLAN-007 |
| §3.3 Priority management | PLAN-007 (priorities), PLAN-009 (SLA targets) |
| §3.5 Investigations, §3.10 Time tracking | PLAN-010 |
| §3.6 Resolution history | PLAN-011 |
| §3.7 Reopened tickets | PLAN-012 |
| §3.8 Kanban | PLAN-008 |
| §3.9 SLA tracking | PLAN-009 |
| §3.11–§3.12 Performance | PLAN-016 |
| §3.13 Knowledge base | PLAN-013 |
| §3.14 Advanced search | PLAN-014 |
| §3.15 Similar tickets | PLAN-015 |
| §4 Database model | PLAN-002 |
| §5 EasyVista independence, import/export | ADR-007, PLAN-017 |
| §6 Security | PLAN-004, PLAN-007 (attachments), PLAN-017 |
| §7 Development requirements | PLAN-001, PLAN-018, PLAN-019 |

## 5. Risks

| Risk | Mitigation |
|---|---|
| Business-time SLA errors (DST, holidays) | Pure domain engine, fixed Clock tests, property tests (ADR-009) |
| Oracle drift | Paired migrations, Oracle IT profile before closing DB phases (ADR-013) |
| Scope creep by the agent | One task, allowed paths, hooks (ADR-017) |
| Real-time complexity | SSE only, client-side ticking, refetch on events (ADR-006) |
| Import of dirty data | Preview + row-level validation + explicit confirmation |

## 6. Current status

Governance established 2026-12-13. **No implementation task has started.** Next task requiring
owner authorization: **TASK-001**.
