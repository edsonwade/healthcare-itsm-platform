# Frontend Architecture

React 18 + TypeScript (strict) · Vite · Tailwind CSS · shadcn/ui (Radix primitives) ·
TanStack Query (server state) · TanStack Table · Recharts · React Router · React Hook Form + Zod
(form validation; Zod/RHF approval recorded in ADR-011) · dnd-kit (Kanban drag and drop, ADR-011).

## 1. Application structure (`frontend/`)

```
frontend/
├── package.json, tsconfig.json (strict), vite.config.ts, tailwind.config.ts, components.json
├── index.html
└── src/
    ├── main.tsx, App.tsx
    ├── app/                 # providers (QueryClient, Router, Theme, Auth), routes.tsx, layout shell
    ├── components/
    │   ├── ui/              # shadcn/ui generated primitives (button, dialog, table, badge, ...)
    │   └── common/          # PriorityBadge, SlaCountdown, SlaStateBadge, StatusBadge, EmptyState,
    │                        # ErrorState, LoadingSkeleton, PageHeader, ConfirmDialog, DataTable
    ├── features/            # one folder per business feature (see §2)
    ├── lib/
    │   ├── api/             # http client, ProblemDetail error type, query keys, SSE client
    │   ├── time/            # duration formatting, countdown hook, timezone helpers
    │   └── utils.ts         # cn() and small pure helpers
    ├── hooks/               # cross-feature hooks (useDebounce, useServerEvents, useAuth)
    ├── styles/              # globals.css with design tokens (CSS variables)
    └── test/                # test setup, MSW handlers, render helpers
```

## 2. Feature modules

Each `features/<name>/` contains `api.ts` (typed calls + React Query hooks), `types.ts`,
`components/`, `pages/`, `schemas.ts` (Zod) and `__tests__/`.

| Feature | Pages / main components |
|---|---|
| `auth` | LoginPage, session bootstrap |
| `dashboard` | DashboardPage: KPI cards, SLA risk list, monthly activity, compliance %, trend charts, date/priority filters |
| `kanban` | KanbanPage (main operational view): 6 columns, TicketCard with priority color, elapsed time, SLA countdown, SLA state; filters (priority, status, analyst), sort (urgency, deadline), inline search |
| `tickets` | TicketListPage (TanStack Table), TicketDetailPage (tabs: overview, status history, investigations, resolutions, SLA, comments, attachments), QuickRegisterDialog, TicketForm |
| `investigations` | InvestigationList, InvestigationForm, SessionTimer (start/pause/stop) |
| `resolutions` | ResolutionTimeline, ResolveDialog, ReopenDialog, ReopenedTicketsPage (highlights multiple reopen cycles) |
| `sla` | SlaPoliciesPage, CalendarPage (working hours, working days, holidays), thresholds |
| `analytics` | PerformancePage (resolution, SLA, quality, workload sections), ScoreBreakdown (explainable), TrendCharts |
| `knowledge` | ArticleListPage, ArticleEditor, ArticleDetail, CreateFromTicket |
| `search` | AdvancedSearchPage (multi-keyword, filters, sorting, pagination), SimilarTicketsPanel (informational) |
| `importexport` | ImportWizard (upload → preview with row errors → confirm), ExportDialog |
| `settings` | Profile, timezone, analysts, categories, tags, score weights |

## 3. Routing

React Router data routers, lazy-loaded feature pages:
`/login`, `/` (redirect to `/kanban`), `/kanban`, `/dashboard`, `/tickets`, `/tickets/new`,
`/tickets/:id`, `/tickets/reopened`, `/knowledge`, `/knowledge/:id`, `/search`, `/analytics`,
`/settings/*`, `/import`. A `RequireAuth` route guard redirects to `/login`; role-gated settings routes.

## 4. State management

- **Server state**: TanStack Query only. Query keys centralized in `lib/api/queryKeys.ts`.
  Mutations invalidate precise keys; Kanban moves use optimistic updates with rollback on 409.
- **Real-time**: `useServerEvents` opens one `EventSource('/api/v1/stream')`, maps events to
  `queryClient.setQueryData` / `invalidateQueries`. Auto-reconnect with backoff.
- **UI state**: local component state; URL search params for filters/sorting/pagination (shareable,
  survives refresh). React context only for auth user, theme and timezone. No extra global store.

## 5. API client

- `lib/api/http.ts`: thin `fetch` wrapper; base `/api/v1`; `credentials: 'include'`; sends
  `X-XSRF-TOKEN` from cookie on mutating requests; parses RFC 9457 `ProblemDetail` into `ApiError`.
- Types: hand-written TypeScript types mirroring backend DTOs (OpenAPI codegen may be adopted via ADR).
- No calls to any host other than the same-origin API. No EasyVista URLs.

## 6. Forms and validation

React Hook Form + Zod schemas per feature mirror backend Bean Validation; server field errors
from `ProblemDetail.errors[]` are mapped back to form fields. Quick registration requires only
EasyVista reference, subject, priority and received date.

## 7. Error handling

- Route-level error boundaries with `ErrorState` and retry.
- Query errors render inline `ErrorState`; mutations show toast with `ProblemDetail.detail`.
- 401 → redirect to login preserving return URL; 403 → "not allowed" state; 409 → conflict
  message with reload action.

## 8. Design system

- shadcn/ui primitives + Tailwind tokens in CSS variables; light and dark themes.
- Priority tokens: P1 critical (red), P2 high (orange), P3 medium (amber), P4 low (blue),
  P5 very low (slate). Always icon/label + color (never color alone).
- SLA state tokens: within (green), approaching (amber), critical (orange), breached (red),
  resolved within (green outline), resolved outside (red outline).
- Typography: Inter/system stack; tabular numerals for countdowns and metrics.
- Every data view implements loading (skeleton), empty and error states. No decorative components.
- Accessibility: WCAG 2.1 AA, keyboard-operable Kanban (dnd-kit keyboard sensor), focus rings,
  `aria-live="polite"` for countdown state changes (not every second).

## 9. Responsive layout

App shell: collapsible sidebar navigation + top bar (search, quick register, user menu).
Breakpoints: ≥1280 full Kanban columns; 768–1279 horizontal scroll columns; <768 column
selector + stacked cards; tables switch to card lists on small screens.

## 10. Testing

Vitest + React Testing Library + MSW for components and hooks; Playwright for end-to-end
critical flows (login, register ticket, Kanban move, resolve/reopen, search). ESLint + Prettier +
`tsc --noEmit` must pass.
