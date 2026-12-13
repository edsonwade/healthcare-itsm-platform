# Plan-to-Skill Mapping

Rule: a plan or task without at least one associated skill is **invalid** and cannot be activated.
The pre-execution hook rejects an active task whose `skills` list is empty or names a skill folder
without `SKILL.md`. The agent must read every listed `SKILL.md` before the first change.

## Plan → skills

| Plan | java-springboot | postgresql | oracle | react-typescript | enterprise-ui-ux | database-design | testing-quality | security | sla-engine | project-documentation |
|---|---|---|---|---|---|---|---|---|---|---|
| PLAN-001 | ● | | | ● | ● | | | ● | | ● |
| PLAN-002 | | ● | ● | | | ● | ● | | ● | |
| PLAN-003 | ● | | | | | | ● | | | |
| PLAN-004 | ● | | | | | ● | ● | ● | | |
| PLAN-005 | | | | ● | ● | | | ● | | |
| PLAN-006 | ● | | | ● | ● | | ● | | | |
| PLAN-007 | ● | | | ● | ● | ● | ● | ● | | |
| PLAN-008 | ● | | | ● | ● | | ● | ● | | |
| PLAN-009 | ● | | | ● | ● | ● | ● | | ● | |
| PLAN-010 | ● | | | ● | ● | | ● | | | |
| PLAN-011 | ● | | | ● | ● | ● | ● | | ● | |
| PLAN-012 | ● | | | ● | ● | | ● | | ● | |
| PLAN-013 | ● | ● | ● | ● | ● | ● | | | | |
| PLAN-014 | ● | ● | ● | ● | ● | | ● | | | |
| PLAN-015 | ● | ● | ● | ● | | | | | | |
| PLAN-016 | ● | | | ● | ● | ● | ● | | ● | |
| PLAN-017 | ● | | | ● | | | ● | ● | | |
| PLAN-018 | | | ● | | | | ● | ● | | |
| PLAN-019 | | | | | | ● | | ● | | ● |

## Task → skills

| Task | Plan | Skills |
|---|---|---|
| TASK-001 | PLAN-001 | java-springboot, security |
| TASK-002 | PLAN-001 | react-typescript, enterprise-ui-ux |
| TASK-003 | PLAN-001 | project-documentation, security |
| TASK-004 | PLAN-002 | database-design, postgresql, oracle |
| TASK-005 | PLAN-002 | database-design, postgresql, oracle |
| TASK-006 | PLAN-002 | database-design, postgresql, oracle, sla-engine |
| TASK-007 | PLAN-002 | database-design, postgresql, oracle |
| TASK-008 | PLAN-003 | java-springboot, testing-quality |
| TASK-009 | PLAN-003 | java-springboot, testing-quality |
| TASK-010 | PLAN-003 | java-springboot, testing-quality |
| TASK-011 | PLAN-004 | security, java-springboot |
| TASK-012 | PLAN-004 | security, java-springboot, testing-quality |
| TASK-013 | PLAN-004 | security, java-springboot, database-design |
| TASK-014 | PLAN-005 | enterprise-ui-ux, react-typescript |
| TASK-015 | PLAN-005 | react-typescript, enterprise-ui-ux |
| TASK-016 | PLAN-005 | react-typescript, security, enterprise-ui-ux |
| TASK-017 | PLAN-006 | java-springboot, testing-quality |
| TASK-018 | PLAN-006 | react-typescript, enterprise-ui-ux |
| TASK-019 | PLAN-007 | java-springboot, database-design |
| TASK-020 | PLAN-007 | java-springboot, database-design, testing-quality |
| TASK-021 | PLAN-007 | java-springboot, security, testing-quality |
| TASK-022 | PLAN-007 | security, java-springboot |
| TASK-023 | PLAN-007 | react-typescript, enterprise-ui-ux |
| TASK-024 | PLAN-008 | java-springboot, security, testing-quality |
| TASK-025 | PLAN-008 | react-typescript, enterprise-ui-ux |
| TASK-026 | PLAN-008 | react-typescript, testing-quality |
| TASK-027 | PLAN-009 | sla-engine, java-springboot, testing-quality |
| TASK-028 | PLAN-009 | sla-engine, java-springboot, database-design, testing-quality |
| TASK-029 | PLAN-009 | sla-engine, java-springboot |
| TASK-030 | PLAN-009 | sla-engine, react-typescript, enterprise-ui-ux |
| TASK-031 | PLAN-010 | java-springboot, testing-quality |
| TASK-032 | PLAN-010 | react-typescript, enterprise-ui-ux |
| TASK-033 | PLAN-011 | java-springboot, database-design, sla-engine, testing-quality |
| TASK-034 | PLAN-011 | react-typescript, enterprise-ui-ux |
| TASK-035 | PLAN-012 | java-springboot, sla-engine, testing-quality |
| TASK-036 | PLAN-012 | react-typescript, enterprise-ui-ux |
| TASK-037 | PLAN-013 | java-springboot, postgresql, oracle, database-design |
| TASK-038 | PLAN-013 | react-typescript, enterprise-ui-ux |
| TASK-039 | PLAN-014 | java-springboot, postgresql, oracle, testing-quality |
| TASK-040 | PLAN-014 | react-typescript, enterprise-ui-ux |
| TASK-041 | PLAN-015 | java-springboot, postgresql, oracle, react-typescript |
| TASK-042 | PLAN-016 | sla-engine, java-springboot, testing-quality |
| TASK-043 | PLAN-016 | java-springboot, database-design, testing-quality |
| TASK-044 | PLAN-016 | react-typescript, enterprise-ui-ux |
| TASK-045 | PLAN-017 | java-springboot, security, testing-quality |
| TASK-046 | PLAN-017 | java-springboot, react-typescript, security |
| TASK-047 | PLAN-018 | testing-quality |
| TASK-048 | PLAN-018 | testing-quality, security, oracle |
| TASK-049 | PLAN-019 | database-design, security, project-documentation |
| TASK-050 | PLAN-019 | project-documentation |

Every one of the 10 skills is used by at least one task; every task has at least one skill.
