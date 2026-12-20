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
  priorities: ['catalog', 'priorities'] as const,
} as const;
