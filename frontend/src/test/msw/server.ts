import { setupServer } from 'msw/node';
import { signedInHandlers } from './authHandlers';
import { dashboardHandler } from './dashboardHandlers';
import { idleStreamHandler, noSlaHandler } from './kanbanHandlers';
import { ticketHandlers } from './ticketHandlers';

/**
 * Shared MSW server for component and hook tests. The default handlers give a signed-in
 * session (see authHandlers.ts), a dashboard (dashboardHandlers.ts), the ticket API
 * (ticketHandlers.ts) and tickets without an SLA cycle (kanbanHandlers.ts), so tests that only
 * pass through /kanban, /dashboard or /tickets need no setup; tests add or override handlers
 * with `server.use(...)`, which `resetHandlers()` undoes after each test. Unhandled requests
 * fail the test (src/test/setup.ts).
 */
export const server = setupServer(
  ...signedInHandlers(),
  dashboardHandler(),
  ...ticketHandlers(),
  noSlaHandler(),
  idleStreamHandler(),
);

/** Absolute URL of an API path as the http client builds it (jsdom origin). */
export const api = (path: string): string => new URL(`/api/v1${path}`, window.location.origin).href;
