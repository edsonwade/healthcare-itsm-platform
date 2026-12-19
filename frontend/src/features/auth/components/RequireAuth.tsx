import type { ReactNode } from 'react';
import { Navigate, useLocation } from 'react-router';
import { LoadingSkeleton } from '@/components/common';
import { useAuth } from '../authContext';

export const CHANGE_PASSWORD_PATH = '/change-password';

export type RequireAuthProps = {
  children: ReactNode;
  /** The change-password page itself is reachable while the forced change is pending. */
  allowPendingPasswordChange?: boolean;
};

/**
 * Route guard (FRONTEND_ARCHITECTURE.md 3): anonymous users go to /login with the current URL
 * as `returnTo`; a user whose password change is pending goes to the change-password page.
 */
export function RequireAuth({ children, allowPendingPasswordChange = false }: RequireAuthProps) {
  const { state } = useAuth();
  const location = useLocation();
  const here = `${location.pathname}${location.search}${location.hash}`;

  if (state.status === 'loading') {
    return (
      <div className="mx-auto max-w-md p-10">
        <LoadingSkeleton rows={3} label="Checking your session…" />
      </div>
    );
  }
  if (state.status === 'anonymous') {
    return <Navigate to={`/login?returnTo=${encodeURIComponent(here)}`} replace />;
  }
  if (state.user.passwordChangeRequired && !allowPendingPasswordChange) {
    return <Navigate to={`${CHANGE_PASSWORD_PATH}?returnTo=${encodeURIComponent(here)}`} replace />;
  }
  return <>{children}</>;
}
