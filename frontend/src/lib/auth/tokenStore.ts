/*
 * In-memory access-token holder (ADR-019). The token lives only in this module variable:
 * never localStorage, sessionStorage, IndexedDB or a readable cookie. A page reload loses it
 * on purpose; the app gets a new one with a silent refresh (HttpOnly refresh cookie).
 */

type Listener = (token: string | null) => void;

let accessToken: string | null = null;
const listeners = new Set<Listener>();

export function getAccessToken(): string | null {
  return accessToken;
}

export function setAccessToken(token: string): void {
  accessToken = token;
  listeners.forEach((listener) => listener(accessToken));
}

export function clearAccessToken(): void {
  accessToken = null;
  listeners.forEach((listener) => listener(accessToken));
}

/** Notified on every set/clear; returns the unsubscribe function. */
export function subscribeToAccessToken(listener: Listener): () => void {
  listeners.add(listener);
  return () => {
    listeners.delete(listener);
  };
}
