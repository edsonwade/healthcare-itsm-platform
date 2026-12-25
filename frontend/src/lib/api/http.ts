import { clearAccessToken, getAccessToken, setAccessToken } from '@/lib/auth/tokenStore';
import { networkError, parseApiError } from './apiError';

/*
 * The only HTTP entry point of the SPA (FRONTEND_ARCHITECTURE.md 5, ADR-019):
 * - same-origin `/api/v1` only; absolute or protocol-relative URLs are rejected;
 * - `Authorization: Bearer` from the in-memory token store, never anything else;
 * - on 401, one single-flight `POST /auth/refresh` shared by every concurrent caller, then one
 *   retry; if the refresh fails the token is cleared and the unauthorized handler runs;
 * - failures surface as ApiError parsed from ProblemDetail.
 */

export const API_BASE = '/api/v1';
const REFRESH_PATH = '/auth/refresh';
/** Required by the backend on the cookie-bearing auth endpoints (refresh, logout). */
export const REQUESTED_WITH_HEADER = { 'X-Requested-With': 'pitscc' } as const;

/** Backend `TokenResponse`. */
export type TokenResponse = {
  accessToken: string;
  tokenType: string;
  expiresIn: number;
  passwordChangeRequired: boolean;
};

export type HttpMethod = 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE';

export type HttpOptions = {
  method?: HttpMethod;
  /** Serialized as JSON; a FormData (file upload) is sent as multipart. */
  body?: unknown;
  headers?: Record<string, string>;
  signal?: AbortSignal;
  /**
   * Attach the Bearer token and refresh/retry once on 401 (default true). Auth endpoints that
   * must not trigger a refresh (login, refresh itself) pass false.
   */
  auth?: boolean;
};

/** Called once a refresh has failed (no valid session): the app redirects to sign-in. */
export type UnauthorizedHandler = () => void;

function redirectToLogin(): void {
  const { pathname, search, hash } = window.location;
  if (pathname === '/login') return;
  const returnTo = encodeURIComponent(`${pathname}${search}${hash}`);
  window.location.assign(`/login?returnTo=${returnTo}`);
}

let unauthorizedHandler: UnauthorizedHandler = redirectToLogin;

/** Replaces the default redirect (the router installs a client-side navigation). */
export function setUnauthorizedHandler(handler: UnauthorizedHandler): void {
  unauthorizedHandler = handler;
}

export function resetUnauthorizedHandler(): void {
  unauthorizedHandler = redirectToLogin;
}

/** Resolves an API path against the page origin; refuses anything that is not same-origin. */
export function apiUrl(path: string): string {
  if (!path.startsWith('/') || path.startsWith('//')) {
    throw new Error(`API paths must be relative to ${API_BASE} and start with "/": ${path}`);
  }
  const url = new URL(`${API_BASE}${path}`, window.location.origin);
  if (url.origin !== window.location.origin) {
    throw new Error(`Refusing a non-same-origin API URL: ${url.href}`);
  }
  return url.href;
}

function isAbort(error: unknown): boolean {
  return error instanceof DOMException && error.name === 'AbortError';
}

/** fetch that turns transport failures into ApiError(status 0) but keeps aborts as aborts. */
async function send(url: string, init: RequestInit): Promise<Response> {
  try {
    return await fetch(url, { ...init, credentials: 'same-origin' });
  } catch (error) {
    if (isAbort(error)) throw error;
    throw networkError(error);
  }
}

let refreshInFlight: Promise<string | null> | null = null;

/**
 * Gets a new access token with the HttpOnly refresh cookie. Concurrent callers share the same
 * request. Resolves to the new token, or null when there is no valid session (the token store
 * is cleared). Used by the 401 retry, the SSE client and the silent refresh on load (TASK-016).
 */
export function refreshAccessToken(): Promise<string | null> {
  refreshInFlight ??= (async () => {
    try {
      const response = await send(apiUrl(REFRESH_PATH), {
        method: 'POST',
        headers: { Accept: 'application/json', ...REQUESTED_WITH_HEADER },
      });
      if (!response.ok) {
        clearAccessToken();
        return null;
      }
      const body = (await response.json()) as TokenResponse;
      setAccessToken(body.accessToken);
      return body.accessToken;
    } catch (error) {
      // Network failure during refresh: keep no stale token, report "no session".
      if (isAbort(error)) throw error;
      clearAccessToken();
      return null;
    } finally {
      refreshInFlight = null;
    }
  })();
  return refreshInFlight;
}

function buildInit(options: HttpOptions, token: string | null): RequestInit {
  const headers: Record<string, string> = { Accept: 'application/json', ...options.headers };
  // For a form the browser writes the Content-Type itself: only it knows the part boundary.
  const isForm = options.body instanceof FormData;
  if (options.body !== undefined && !isForm) headers['Content-Type'] = 'application/json';
  if (token !== null) headers.Authorization = `Bearer ${token}`;
  return {
    method: options.method ?? 'GET',
    headers,
    ...(options.body !== undefined
      ? { body: isForm ? (options.body as FormData) : JSON.stringify(options.body) }
      : {}),
    ...(options.signal !== undefined ? { signal: options.signal } : {}),
  };
}

async function readBody<T>(response: Response): Promise<T> {
  if (response.status === 204 || response.headers.get('content-length') === '0') {
    return undefined as T;
  }
  const contentType = response.headers.get('content-type') ?? '';
  if (!contentType.includes('json')) return undefined as T;
  return (await response.json()) as T;
}

/** Sends the request with the token rules above; resolves with a 2xx response or throws ApiError. */
async function request(path: string, options: HttpOptions): Promise<Response> {
  const url = apiUrl(path);
  const useAuth = options.auth ?? true;

  let response = await send(url, buildInit(options, useAuth ? getAccessToken() : null));

  if (response.status === 401 && useAuth) {
    const token = await refreshAccessToken();
    if (token === null) {
      unauthorizedHandler();
      throw await parseApiError(response);
    }
    // Exactly one retry: a second 401 is returned to the caller, never another refresh loop.
    response = await send(url, buildInit(options, token));
  }

  if (!response.ok) throw await parseApiError(response);
  return response;
}

/** Calls `API_BASE + path`; resolves with the parsed JSON body or throws ApiError. */
export async function http<T>(path: string, options: HttpOptions = {}): Promise<T> {
  return readBody<T>(await request(path, options));
}

export type DownloadedFile = {
  /** From Content-Disposition; null when the server gave none. */
  fileName: string | null;
  content: Blob;
};

/** Same as `http`, for endpoints that answer with a file. */
export async function httpFile(path: string, options: HttpOptions = {}): Promise<DownloadedFile> {
  const response = await request(path, { ...options, headers: { Accept: '*/*' } });
  const disposition = response.headers.get('content-disposition') ?? '';
  return {
    fileName: /filename="([^"]+)"/.exec(disposition)?.[1] ?? null,
    content: await response.blob(),
  };
}
