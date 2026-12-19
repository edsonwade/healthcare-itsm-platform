import { http, REQUESTED_WITH_HEADER, type TokenResponse } from '@/lib/api/http';
import { clearAccessToken, getAccessToken, setAccessToken } from '@/lib/auth/tokenStore';
import type { CurrentUser, LoginCredentials, PasswordChange } from './types';

/*
 * Calls to the JWT auth endpoints (ADR-019). The access token goes only to the in-memory token
 * store; the refresh token is an HttpOnly cookie the browser handles.
 */

/** `POST /auth/login`: no Bearer and no refresh-on-401 (a 401 here means bad credentials). */
export async function login(credentials: LoginCredentials): Promise<TokenResponse> {
  const tokens = await http<TokenResponse>('/auth/login', {
    method: 'POST',
    body: credentials,
    auth: false,
  });
  setAccessToken(tokens.accessToken);
  return tokens;
}

export function fetchCurrentUser(): Promise<CurrentUser> {
  return http<CurrentUser>('/auth/me');
}

/** `POST /auth/password`: every earlier token stops working; the response carries a new pair. */
export async function changePassword(change: PasswordChange): Promise<TokenResponse> {
  const tokens = await http<TokenResponse>('/auth/password', { method: 'POST', body: change });
  setAccessToken(tokens.accessToken);
  return tokens;
}

/**
 * `POST /auth/logout`: revokes the refresh family (cookie) and deny-lists the current access
 * token. The local token is cleared whatever the outcome, so a network failure still signs out
 * of this tab.
 */
export async function logout(): Promise<void> {
  const token = getAccessToken();
  try {
    await http<undefined>('/auth/logout', {
      method: 'POST',
      auth: false, // never refresh just to sign out
      headers: {
        ...REQUESTED_WITH_HEADER,
        ...(token !== null ? { Authorization: `Bearer ${token}` } : {}),
      },
    });
  } finally {
    clearAccessToken();
  }
}
