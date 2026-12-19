import { setupServer } from 'msw/node';

/**
 * Shared MSW server for component and hook tests. Tests register their own handlers with
 * `server.use(...)`; unhandled requests fail the test (see src/test/setup.ts).
 */
export const server = setupServer();

/** Absolute URL of an API path as the http client builds it (jsdom origin). */
export const api = (path: string): string => new URL(`/api/v1${path}`, window.location.origin).href;
