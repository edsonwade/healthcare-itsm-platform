import { afterEach, describe, expect, it, vi } from 'vitest';
import {
  clearAccessToken,
  getAccessToken,
  setAccessToken,
  subscribeToAccessToken,
} from '@/lib/auth/tokenStore';

describe('tokenStore', () => {
  afterEach(() => {
    clearAccessToken();
  });

  it('keeps the token in memory only', () => {
    setAccessToken('in-memory');
    expect(getAccessToken()).toBe('in-memory');
    expect(window.localStorage.length).toBe(0);
    expect(window.sessionStorage.length).toBe(0);
    expect(document.cookie).toBe('');
    clearAccessToken();
    expect(getAccessToken()).toBeNull();
  });

  it('notifies subscribers until they unsubscribe', () => {
    const listener = vi.fn();
    const unsubscribe = subscribeToAccessToken(listener);
    setAccessToken('a');
    clearAccessToken();
    unsubscribe();
    setAccessToken('b');
    expect(listener.mock.calls).toEqual([['a'], [null]]);
  });
});
