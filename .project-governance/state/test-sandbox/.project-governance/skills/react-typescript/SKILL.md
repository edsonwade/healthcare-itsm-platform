---
name: react-typescript
description: Frontend implementation rules for PITSCC (React + strict TypeScript, feature folders, TanStack Query, SSE, forms with RHF + Zod, testing).
---

# Skill: react-typescript

## Purpose
Implement frontend features that conform to `architecture/FRONTEND_ARCHITECTURE.md`.

## When to use
Any task changing files under `frontend/`.

## Required knowledge
React 18 hooks, TypeScript strict mode, Vite, React Router, TanStack Query v5, TanStack Table v8,
React Hook Form, Zod, dnd-kit, Recharts, EventSource, Vitest, React Testing Library, MSW.

## Technical standards
- `strict: true`, no `any` (use `unknown` + narrowing), no non-null assertions without comment.
- Feature folder structure: `api.ts`, `types.ts`, `schemas.ts`, `components/`, `pages/`, `__tests__/`.
- Server data only via React Query hooks in `features/<x>/api.ts`; query keys from `lib/api/queryKeys.ts`.
- HTTP only through `lib/api/http.ts` (credentials, CSRF header, ProblemDetail parsing).
- Filters, sorting, pagination in URL search params.
- Time display through `lib/time` helpers using the user timezone; countdowns via `useCountdown`.
- Components: function components, named exports, props typed with `type`; files PascalCase.

## Project conventions
- Dependencies limited to the stack + ADR-011 list. Use `npm` (lockfile `package-lock.json`).
- Import alias `@/` → `src/`.
- No inline styles except dynamic values; Tailwind classes via `cn()`.

## Allowed operations
Create/modify frontend files in allowed paths; `npm ci`, `npm install <approved-pkg>` (local),
`npm run build|lint|test|typecheck`, `npx shadcn@latest add <component>` (generates into `components/ui`).

## Prohibited operations
`npm install -g`, unapproved packages, storing auth tokens in localStorage/sessionStorage,
`dangerouslySetInnerHTML` (use sanitized markdown renderer), fetching non-same-origin URLs,
any EasyVista URL, disabling ESLint rules project-wide.

## Implementation guidelines
1. Define types and Zod schemas from the backend DTO contract.
2. Add API hooks with precise invalidation (and optimistic update where specified).
3. Build components using `components/common` and `components/ui`.
4. Implement loading, empty and error states.
5. Write tests with MSW handlers; run lint, type-check, tests.

## Testing requirements
RTL tests for each page and non-trivial component (user-centric queries), hook tests for
countdown and SSE handling (fake timers), MSW for API; Playwright for E2E tasks.

## Validation checklist
- [ ] `npm run lint`, `npm run typecheck` (`tsc --noEmit`), `npm run test` green
- [ ] No `any`; no unapproved deps
- [ ] Loading/empty/error states present
- [ ] Accessible names on interactive elements
- [ ] Outputs recorded as evidence

## Related plans
PLAN-001, 005, 006, 007, 008, 009, 010, 011, 012, 013, 014, 015, 016, 017.

## Related tasks
TASK-002, 014–016, 018, 023, 025, 026, 030, 032, 034, 036, 038, 040, 041, 044, 046.
