import { delay, http as rest, HttpResponse } from 'msw';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ApiError } from '@/lib/api/apiError';
import {
  apiUrl,
  http,
  httpFile,
  refreshAccessToken,
  resetUnauthorizedHandler,
  setUnauthorizedHandler,
} from '@/lib/api/http';
import { clearAccessToken, getAccessToken, setAccessToken } from '@/lib/auth/tokenStore';
import { api, server } from '@/test/msw/server';

const tokenBody = (accessToken: string) => ({
  accessToken,
  tokenType: 'Bearer',
  expiresIn: 600,
  passwordChangeRequired: false,
});

/** Answers 200 only to the given token, 401 otherwise; records every Authorization header. */
function protectedEndpoint(path: string, validToken: string, seen: (string | null)[]) {
  return rest.get(api(path), ({ request }) => {
    const auth = request.headers.get('Authorization');
    seen.push(auth);
    return auth === `Bearer ${validToken}`
      ? HttpResponse.json({ ok: path })
      : HttpResponse.json(
          { title: 'Unauthorized', status: 401, detail: 'Token expired' },
          { status: 401, headers: { 'Content-Type': 'application/problem+json' } },
        );
  });
}

describe('http client', () => {
  const onUnauthorized = vi.fn();

  beforeEach(() => {
    clearAccessToken();
    onUnauthorized.mockReset();
    setUnauthorizedHandler(onUnauthorized);
  });

  afterEach(() => {
    resetUnauthorizedHandler();
    clearAccessToken();
  });

  it('sends the Bearer token from the in-memory store and parses JSON', async () => {
    const seen: (string | null)[] = [];
    server.use(protectedEndpoint('/tickets', 'token-1', seen));
    setAccessToken('token-1');

    await expect(http('/tickets')).resolves.toEqual({ ok: '/tickets' });
    expect(seen).toEqual(['Bearer token-1']);
  });

  it('sends no Authorization header without a token, and none when auth is off', async () => {
    const seen: (string | null)[] = [];
    server.use(
      rest.post(api('/auth/login'), ({ request }) => {
        seen.push(request.headers.get('Authorization'));
        return HttpResponse.json(tokenBody('t'));
      }),
    );
    await http('/auth/login', { method: 'POST', body: { username: 'a' }, auth: false });
    setAccessToken('secret');
    await http('/auth/login', { method: 'POST', body: { username: 'a' }, auth: false });
    expect(seen).toEqual([null, null]);
  });

  it('never writes the token to web storage or cookies', async () => {
    server.use(rest.post(api('/auth/refresh'), () => HttpResponse.json(tokenBody('fresh'))));
    setAccessToken('initial');
    await refreshAccessToken();

    expect(getAccessToken()).toBe('fresh');
    expect(window.localStorage.length).toBe(0);
    expect(window.sessionStorage.length).toBe(0);
    expect(document.cookie).toBe('');
  });

  it('on 401 refreshes once and retries the request once with the new token', async () => {
    const seen: (string | null)[] = [];
    const refreshRequests: Request[] = [];
    server.use(
      protectedEndpoint('/tickets', 'fresh', seen),
      rest.post(api('/auth/refresh'), ({ request }) => {
        refreshRequests.push(request.clone());
        return HttpResponse.json(tokenBody('fresh'));
      }),
    );
    setAccessToken('expired');

    await expect(http('/tickets')).resolves.toEqual({ ok: '/tickets' });
    expect(seen).toEqual(['Bearer expired', 'Bearer fresh']);
    expect(refreshRequests).toHaveLength(1);
    expect(refreshRequests[0]?.headers.get('X-Requested-With')).toBe('pitscc');
    expect(refreshRequests[0]?.headers.get('Authorization')).toBeNull();
    expect(refreshRequests[0]?.credentials).toBe('same-origin');
    expect(getAccessToken()).toBe('fresh');
    expect(onUnauthorized).not.toHaveBeenCalled();
  });

  it('shares one refresh between concurrent 401s', async () => {
    const seen: (string | null)[] = [];
    let refreshCalls = 0;
    server.use(
      protectedEndpoint('/a', 'fresh', seen),
      protectedEndpoint('/b', 'fresh', seen),
      protectedEndpoint('/c', 'fresh', seen),
      rest.post(api('/auth/refresh'), async () => {
        refreshCalls += 1;
        await delay(30); // keep the refresh in flight while the other 401s arrive
        return HttpResponse.json(tokenBody('fresh'));
      }),
    );
    setAccessToken('expired');

    const results = await Promise.all([http('/a'), http('/b'), http('/c')]);
    expect(results).toEqual([{ ok: '/a' }, { ok: '/b' }, { ok: '/c' }]);
    expect(refreshCalls).toBe(1);
    expect(seen.filter((h) => h === 'Bearer fresh')).toHaveLength(3);
  });

  it('when the refresh fails: clears the token, calls the unauthorized handler, throws 401', async () => {
    const seen: (string | null)[] = [];
    server.use(
      protectedEndpoint('/tickets', 'never', seen),
      rest.post(api('/auth/refresh'), () =>
        HttpResponse.json({ title: 'Unauthorized', status: 401 }, { status: 401 }),
      ),
    );
    setAccessToken('expired');

    const error = await http('/tickets').catch((e: unknown) => e);
    expect(error).toBeInstanceOf(ApiError);
    expect((error as ApiError).status).toBe(401);
    expect(getAccessToken()).toBeNull();
    expect(onUnauthorized).toHaveBeenCalledOnce();
    expect(seen).toHaveLength(1); // no retry without a new token
  });

  it('retries only once: a second 401 is returned, not another refresh', async () => {
    let refreshCalls = 0;
    let calls = 0;
    server.use(
      rest.get(api('/tickets'), () => {
        calls += 1;
        return HttpResponse.json({ title: 'Unauthorized', status: 401 }, { status: 401 });
      }),
      rest.post(api('/auth/refresh'), () => {
        refreshCalls += 1;
        return HttpResponse.json(tokenBody('fresh'));
      }),
    );
    setAccessToken('expired');

    await expect(http('/tickets')).rejects.toMatchObject({ status: 401 });
    expect(calls).toBe(2);
    expect(refreshCalls).toBe(1);
    expect(onUnauthorized).not.toHaveBeenCalled();
  });

  it('does not refresh on 401 for calls made with auth off (e.g. login)', async () => {
    let refreshCalls = 0;
    server.use(
      rest.post(api('/auth/login'), () =>
        HttpResponse.json(
          { title: 'Unauthorized', status: 401, detail: 'Bad credentials' },
          {
            status: 401,
          },
        ),
      ),
      rest.post(api('/auth/refresh'), () => {
        refreshCalls += 1;
        return HttpResponse.json(tokenBody('x'));
      }),
    );
    await expect(
      http('/auth/login', { method: 'POST', body: {}, auth: false }),
    ).rejects.toMatchObject({ status: 401, detail: 'Bad credentials' });
    expect(refreshCalls).toBe(0);
  });

  it('parses ProblemDetail into ApiError with traceId and field errors', async () => {
    server.use(
      rest.post(api('/tickets'), () =>
        HttpResponse.json(
          {
            type: 'about:blank',
            title: 'Bad Request',
            status: 400,
            detail: 'The request has invalid values.',
            instance: '/api/v1/tickets',
            traceId: 'abc123',
            errors: [
              { field: 'subject', message: 'must not be blank' },
              { field: 'priority' }, // malformed entry is dropped
            ],
          },
          { status: 400, headers: { 'Content-Type': 'application/problem+json' } },
        ),
      ),
    );
    setAccessToken('t');

    const error = (await http('/tickets', { method: 'POST', body: {} }).catch(
      (e: unknown) => e,
    )) as ApiError;
    expect(error).toBeInstanceOf(ApiError);
    expect(error).toMatchObject({
      status: 400,
      title: 'Bad Request',
      detail: 'The request has invalid values.',
      instance: '/api/v1/tickets',
      traceId: 'abc123',
      isClientError: true,
    });
    expect(error.errors).toEqual([{ field: 'subject', message: 'must not be blank' }]);
    expect(error.message).toBe('The request has invalid values.');
  });

  it('builds an ApiError for non-JSON error bodies', async () => {
    server.use(rest.get(api('/x'), () => new HttpResponse('upstream down', { status: 502 })));
    await expect(http('/x')).rejects.toMatchObject({ status: 502, isClientError: false });
  });

  it('turns network failures into ApiError with status 0', async () => {
    server.use(rest.get(api('/x'), () => HttpResponse.error()));
    await expect(http('/x')).rejects.toMatchObject({ status: 0, title: 'Network error' });
  });

  it('resolves undefined for 204 responses', async () => {
    server.use(rest.delete(api('/x'), () => new HttpResponse(null, { status: 204 })));
    await expect(http('/x', { method: 'DELETE' })).resolves.toBeUndefined();
  });

  it('sends JSON bodies with the content type', async () => {
    let received: unknown;
    let contentType: string | null = null;
    server.use(
      rest.post(api('/x'), async ({ request }) => {
        contentType = request.headers.get('Content-Type');
        received = await request.json();
        return HttpResponse.json({});
      }),
    );
    await http('/x', { method: 'POST', body: { a: 1 } });
    expect(contentType).toBe('application/json');
    expect(received).toEqual({ a: 1 });
  });

  it('leaves the content type of a form to the browser', async () => {
    let contentType: string | null = null;
    server.use(
      rest.post(api('/x'), ({ request }) => {
        contentType = request.headers.get('Content-Type');
        return HttpResponse.json({});
      }),
    );
    const form = new FormData();
    form.append('timeZone', 'UTC');
    await http('/x', { method: 'POST', body: form });
    expect(contentType).not.toBe('application/json');
  });

  it('downloads a file with its name, refreshing the token like any other call', async () => {
    const seen: (string | null)[] = [];
    server.use(
      rest.get(api('/file'), ({ request }) => {
        seen.push(request.headers.get('Authorization'));
        return seen.length === 1
          ? HttpResponse.json({ title: 'Unauthorized', status: 401 }, { status: 401 })
          : new HttpResponse('a;b', {
              headers: { 'Content-Disposition': 'attachment; filename="a.csv"' },
            });
      }),
      rest.post(api('/auth/refresh'), () => HttpResponse.json(tokenBody('fresh'))),
    );
    setAccessToken('expired');
    const file = await httpFile('/file');
    expect(file.fileName).toBe('a.csv');
    expect(file.content.size).toBe(3);
    expect(seen).toEqual(['Bearer expired', 'Bearer fresh']);

    server.use(rest.get(api('/file'), () => HttpResponse.json({ detail: 'No.' }, { status: 422 })));
    await expect(httpFile('/file')).rejects.toMatchObject({ status: 422, detail: 'No.' });
  });

  it.each(['https://evil.example/api', '//evil.example/api', 'tickets'])(
    'refuses non-same-origin or malformed path %s',
    (path) => {
      expect(() => apiUrl(path)).toThrow();
    },
  );
});
