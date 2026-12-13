---
name: enterprise-ui-ux
description: UI/UX standards for PITSCC (design tokens, priority and SLA visual language, Kanban ergonomics, accessibility, responsive layouts, states).
---

# Skill: enterprise-ui-ux

## Purpose
Make every screen fast to scan for an analyst under time pressure: what needs action, how urgent,
how much SLA time is left.

## When to use
Any task that creates or changes UI screens, components or design tokens.

## Required knowledge
shadcn/ui and Radix primitives, Tailwind tokens, WCAG 2.1 AA, data-dense table and board design,
Recharts accessibility patterns.

## Technical standards
- Tokens only (CSS variables) for colors; no raw hex in components.
- Priority visual language: P1 red, P2 orange, P3 amber, P4 blue, P5 slate, always with label (`P1 Critical`) and icon; never color alone.
- SLA states: within (green), approaching (amber), critical (orange, pulsing border allowed only here), breached (red + icon + overdue time), resolved within/outside (outlined), paused (pause icon), not configured (muted, link to settings).
- Numbers: tabular numerals; durations formatted `2d 03h 15m`; countdown shows seconds only under 1 h.
- Every data view: skeleton loading, empty state with next action, error state with retry.
- Contrast ≥ 4.5:1 text, ≥ 3:1 UI; visible focus; full keyboard support (Kanban uses dnd-kit keyboard sensor).
- `aria-live="polite"` only for SLA state changes, never for each countdown tick.

## Project conventions
- Kanban is the home screen. Cards order: urgency (SLA state severity, then remaining time, then priority).
- Destructive-looking actions (archive) use ConfirmDialog; transitions to Resolved/Reopened open a dialog requiring summary/reason.
- Similar-ticket suggestions are labeled "For reference only" and never prefill/apply solutions automatically.
- Layout: sidebar + top bar with global search and "Quick register" (keyboard shortcut `N`).

## Allowed operations
Create/modify components, tokens and pages within allowed paths; add shadcn components.

## Prohibited operations
Decorative or meaningless components, animations beyond 200 ms except critical SLA pulse,
color-only status, new UI libraries outside ADR-011, hiding errors silently.

## Implementation guidelines
1. Sketch the information hierarchy (what decision does the screen support?).
2. Compose from `components/common` first; add new common component only if reused twice.
3. Check states (loading/empty/error/overflow/long text) and breakpoints (≥1280, 768–1279, <768).
4. Run axe in component tests.

## Testing requirements
RTL tests asserting accessible names, keyboard interactions for Kanban, axe (`vitest-axe` or
`jest-axe` equivalent approved under ADR-011 test tooling) without violations.

## Validation checklist
- [ ] Tokens used, no raw colors
- [ ] Priority/SLA shown with text + icon + color
- [ ] Loading/empty/error states
- [ ] Keyboard path works; axe clean
- [ ] Responsive at 3 breakpoints

## Related plans
PLAN-001, 005, 006, 007, 008, 009, 010, 011, 012, 013, 014, 016.

## Related tasks
TASK-002, 014–016, 018, 023, 025, 030, 032, 034, 036, 038, 040, 044.
