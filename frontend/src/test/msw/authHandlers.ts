import { http as rest, HttpResponse } from 'msw';
import type { CurrentUser } from '@/features/auth/types';

/*
 * Auth endpoint handlers for tests. By default the test server has a signed-in session (the
 * silent refresh succeeds and /auth/me returns `testUser`), so screens behind RequireAuth render.
 * Tests about anonymous users or failures override these with `server.use(...)`.
 * Token values are generated per call: no fixed credentials in the repository.
 */

// Origin wildcard: these handlers are built when the module loads, also in node-environment
// test files where `window` does not exist.
const apiUrl = (path: string) => `*/api/v1${path}`;

export const testUser: CurrentUser = {
  id: '00000000-0000-4000-8000-000000000001',
  username: 'owner',
  displayName: 'Test Owner',
  role: 'OWNER',
  timeZone: 'Europe/Lisbon',
  passwordChangeRequired: false,
};

export const newToken = (): string => `test-${crypto.randomUUID()}`;

export const tokenResponse = (accessToken = newToken(), passwordChangeRequired = false) => ({
  accessToken,
  tokenType: 'Bearer',
  expiresIn: 600,
  passwordChangeRequired,
});

const unauthorized = () =>
  HttpResponse.json(
    { title: 'Unauthorized', status: 401, detail: 'Authentication is required.' },
    { status: 401, headers: { 'Content-Type': 'application/problem+json' } },
  );

/** Silent refresh succeeds and /auth/me returns `user`. */
export function signedInHandlers(user: CurrentUser = testUser) {
  return [
    rest.post(apiUrl('/auth/refresh'), () => HttpResponse.json(tokenResponse())),
    rest.get(apiUrl('/auth/me'), ({ request }) =>
      request.headers.get('Authorization')?.startsWith('Bearer ')
        ? HttpResponse.json(user)
        : unauthorized(),
    ),
    rest.post(apiUrl('/auth/logout'), () => new HttpResponse(null, { status: 204 })),
  ];
}

/** No refresh cookie: the silent refresh fails, the user is anonymous. */
export function anonymousHandlers() {
  return [
    rest.post(apiUrl('/auth/refresh'), unauthorized),
    rest.get(apiUrl('/auth/me'), unauthorized),
    rest.post(apiUrl('/auth/logout'), () => new HttpResponse(null, { status: 204 })),
  ];
}
