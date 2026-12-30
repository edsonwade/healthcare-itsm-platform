/**
 * Central query keys (react-typescript skill): features add their keys here so mutations and
 * server events can invalidate precisely. Keys are tuples, most general segment first.
 */
export const queryKeys = {
  auth: {
    all: ['auth'] as const,
    me: () => [...queryKeys.auth.all, 'me'] as const,
  },
  /** SLA configuration and per-ticket SLA (TASK-028). */
  sla: {
    all: ['sla'] as const,
    policies: (includeInactive: boolean) =>
      [...queryKeys.sla.all, 'policies', { includeInactive }] as const,
    policyLists: () => [...queryKeys.sla.all, 'policies'] as const,
    calendars: () => [...queryKeys.sla.all, 'calendars'] as const,
    ticket: (ticketId: string) => [...queryKeys.sla.all, 'ticket', ticketId] as const,
  },
  /** File imports (TASK-046): one import with its counts, and its rows by filter and page. */
  imports: {
    all: ['imports'] as const,
    job: (id: string) => [...queryKeys.imports.all, id] as const,
    rows: (id: string, filter: string, page: number) =>
      [...queryKeys.imports.job(id), 'rows', { filter, page }] as const,
  },
  priorities: ['catalog', 'priorities'] as const,
  /** Notification center (TASK-053). */
  notifications: {
    all: ['notifications'] as const,
    list: (page: number) => [...queryKeys.notifications.all, 'list', { page }] as const,
    unreadCount: () => [...queryKeys.notifications.all, 'unread-count'] as const,
  },
} as const;
