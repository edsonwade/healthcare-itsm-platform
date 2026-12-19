/** Backend roles (SecurityConfig). VIEWER is read-only. */
export type Role = 'OWNER' | 'ANALYST' | 'VIEWER';

/** `GET /api/v1/auth/me` (backend `CurrentUserResponse`). */
export type CurrentUser = {
  id: string;
  username: string;
  displayName: string;
  role: Role;
  timeZone: string;
  passwordChangeRequired: boolean;
};

export type LoginCredentials = {
  username: string;
  password: string;
};

export type PasswordChange = {
  currentPassword: string;
  newPassword: string;
};

export type AuthState =
  { status: 'loading' } | { status: 'anonymous' } | { status: 'authenticated'; user: CurrentUser };
