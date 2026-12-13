---
name: project-documentation
description: Documentation rules for PITSCC (README, installation, operations, user guide, API docs, ADR updates, task reports, Docker/infrastructure notes).
---

# Skill: project-documentation

## Purpose
Keep documentation accurate, minimal and useful for installing, operating and using the application,
and keep governance records (ADRs, task reports) traceable.

## When to use
Tasks producing README/docs/infrastructure documentation, and the reporting step of every task.

## Required knowledge
Markdown, Docker Compose, Springdoc OpenAPI export, the architecture documents.

## Technical standards
- Docs in English (code and docs language), concise, task-oriented ("How to ...").
- Every command shown must have been executed successfully in the task (or marked "not verified").
- Paths are project-relative. No secrets, real hostnames or real EasyVista data in examples.
- Diagrams in Markdown/ASCII or Mermaid inside Markdown.

## Project conventions
- `README.md`: what it is, quick start, links to `docs/`.
- `docs/installation.md`, `docs/operations.md` (backup/restore/upgrade), `docs/user-guide.md`,
  `docs/api.md` (+ exported `openapi.json`).
- Architecture changes → ADR entry first.
- Task report format: see `agents/TASK_EXECUTION_RULES.md` §5.

## Allowed operations
Create/modify documentation within allowed paths; export OpenAPI by running the app locally.

## Prohibited operations
Editing governance files outside a GOV task; documenting features that do not exist; copying
large third-party texts; publishing documentation anywhere outside the project.

## Implementation guidelines
1. Identify the reader (owner installing, analyst using).
2. Verify each step by running it; record the output summary.
3. Cross-link instead of duplicating.

## Testing requirements
Clean-install rehearsal for installation docs (PLAN-019); link check of relative links.

## Validation checklist
- [ ] Every command verified or flagged
- [ ] No secrets or real data
- [ ] Links resolve
- [ ] Matches current behavior

## Related plans
PLAN-001, 019 (and the reporting step of all plans).

## Related tasks
TASK-003, 049, 050.
