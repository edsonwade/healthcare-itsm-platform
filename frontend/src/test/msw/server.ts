import { setupServer } from 'msw/node';
import { signedInHandlers } from './authHandlers';
import { dashboardHandler } from './dashboardHandlers';
import { idleStreamHandler, noSlaHandler } from './kanbanHandlers';
import { noNotificationsHandler } from './notificationHandlers';
import {
  emptyChecklistHandler,
  emptySearchHandler,
  noSimilarTicketsHandler,
} from './searchHandlers';
import { ticketHandlers } from './ticketHandlers';

/**
 * Shared MSW server for component and hook tests. The default handlers give a signed-in
 * session (see authHandlers.ts), a dashboard (dashboardHandlers.ts), the ticket API
 * (ticketHandlers.ts), tickets without an SLA cycle (kanbanHandlers.ts), empty notifications
 * (notificationHandlers.ts), and a search without results and tickets without similar ones
 * (searchHandlers.ts), so tests that only pass through /kanban, /dashboard, /tickets or
 * /search need no setup; tests add or override handlers with `server.use(...)`, which
 * `resetHandlers()` undoes after each test. Unhandled requests fail the test (src/test/setup.ts).
 */
export const server = setupServer(
  ...signedInHandlers(),
  dashboardHandler(),
  ...ticketHandlers(),
  noSlaHandler(),
  idleStreamHandler(),
  ...noNotificationsHandler(),
  emptySearchHandler(),
  noSimilarTicketsHandler(),
  emptyChecklistHandler(),
);

/** Absolute URL of an API path as the http client builds it (jsdom origin). */
export const api = (path: string): string => new URL(`/api/v1${path}`, window.location.origin).href;
