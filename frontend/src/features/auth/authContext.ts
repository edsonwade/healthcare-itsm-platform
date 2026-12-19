import { createContext, useContext } from 'react';
import type { AuthState, CurrentUser, LoginCredentials, PasswordChange } from './types';

export type AuthContextValue = {
  state: AuthState;
  /** Signs in and loads the account; resolves to the signed-in user. */
  signIn: (credentials: LoginCredentials) => Promise<CurrentUser>;
  /** Changes the password (also the forced first change) and reloads the account. */
  changePassword: (change: PasswordChange) => Promise<CurrentUser>;
  /** Calls /auth/logout, clears the in-memory token and cached server data. */
  signOut: () => Promise<void>;
};

export const AuthContext = createContext<AuthContextValue | null>(null);

export function useAuth(): AuthContextValue {
  const value = useContext(AuthContext);
  if (value === null) throw new Error('useAuth must be used inside <AuthProvider>');
  return value;
}
