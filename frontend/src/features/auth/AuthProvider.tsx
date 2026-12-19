import { useQueryClient } from '@tanstack/react-query';
import { useCallback, useEffect, useMemo, useState, type ReactNode } from 'react';
import { refreshAccessToken } from '@/lib/api/http';
import { queryKeys } from '@/lib/api/queryKeys';
import { clearAccessToken, subscribeToAccessToken } from '@/lib/auth/tokenStore';
import * as authApi from './api';
import { AuthContext, type AuthContextValue } from './authContext';
import type { AuthState, CurrentUser } from './types';

/**
 * Session state for the SPA (ADR-019). On load it tries a silent refresh with the HttpOnly
 * cookie; with a token it loads `/auth/me`, otherwise the user is anonymous. When the token
 * store is cleared (failed refresh, logout) the session ends here too, so guarded routes
 * redirect to sign-in.
 */
export function AuthProvider({ children }: { children: ReactNode }) {
  const queryClient = useQueryClient();
  const [state, setState] = useState<AuthState>({ status: 'loading' });

  const loadUser = useCallback(async (): Promise<CurrentUser> => {
    const user = await authApi.fetchCurrentUser();
    queryClient.setQueryData(queryKeys.auth.me(), user);
    setState({ status: 'authenticated', user });
    return user;
  }, [queryClient]);

  // Silent refresh on load.
  useEffect(() => {
    let cancelled = false;
    void (async () => {
      try {
        const token = await refreshAccessToken();
        if (token === null) {
          if (!cancelled) setState({ status: 'anonymous' });
          return;
        }
        const user = await authApi.fetchCurrentUser();
        if (cancelled) return;
        queryClient.setQueryData(queryKeys.auth.me(), user);
        setState({ status: 'authenticated', user });
      } catch {
        clearAccessToken();
        if (!cancelled) setState({ status: 'anonymous' });
      }
    })();
    return () => {
      cancelled = true;
    };
  }, [queryClient]);

  // A cleared token ends the session (failed refresh in any request, or logout).
  useEffect(
    () =>
      subscribeToAccessToken((token) => {
        if (token === null) {
          setState((current) => (current.status === 'loading' ? current : { status: 'anonymous' }));
        }
      }),
    [],
  );

  const signIn = useCallback<AuthContextValue['signIn']>(
    async (credentials) => {
      await authApi.login(credentials);
      return loadUser();
    },
    [loadUser],
  );

  const changePassword = useCallback<AuthContextValue['changePassword']>(
    async (change) => {
      await authApi.changePassword(change);
      return loadUser();
    },
    [loadUser],
  );

  const signOut = useCallback<AuthContextValue['signOut']>(async () => {
    try {
      await authApi.logout();
    } catch {
      // Server unreachable: the local sign-out still happens (token already cleared by logout()).
      // The refresh family then ends by its idle lifetime (ADR-019, 30 min by default).
    } finally {
      queryClient.clear();
      setState({ status: 'anonymous' });
    }
  }, [queryClient]);

  const value = useMemo<AuthContextValue>(
    () => ({ state, signIn, changePassword, signOut }),
    [state, signIn, changePassword, signOut],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}
