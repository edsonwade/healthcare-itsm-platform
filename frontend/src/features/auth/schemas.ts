import { z } from 'zod';

/*
 * Client-side checks mirror the backend (LoginRequest, ChangePasswordRequest, PasswordPolicy).
 * The server stays authoritative: its 422 detail (e.g. "Password is too common.") is shown too.
 */

export const PASSWORD_MIN_LENGTH = 12;
export const PASSWORD_MAX_LENGTH = 128;

/** Counts code points like the backend (`codePointCount`), not UTF-16 units. */
const codePoints = (value: string) => [...value].length;

export const loginSchema = z.object({
  username: z.string().trim().min(1, 'Enter your username.').max(100, 'Username is too long.'),
  password: z.string().min(1, 'Enter your password.').max(256, 'Password is too long.'),
});

export type LoginValues = z.infer<typeof loginSchema>;

export function changePasswordSchema(username: string) {
  return z
    .object({
      currentPassword: z.string().min(1, 'Enter your current password.').max(256),
      newPassword: z
        .string()
        .refine((v) => v.trim().length > 0, 'Enter a new password.')
        .refine(
          (v) => codePoints(v) >= PASSWORD_MIN_LENGTH,
          `Use at least ${PASSWORD_MIN_LENGTH} characters.`,
        )
        .refine(
          (v) => codePoints(v) <= PASSWORD_MAX_LENGTH,
          `Use at most ${PASSWORD_MAX_LENGTH} characters.`,
        )
        .refine(
          (v) => username.trim() === '' || !v.toLowerCase().includes(username.trim().toLowerCase()),
          'The password must not contain your username.',
        ),
      confirmPassword: z.string(),
    })
    .refine((values) => values.newPassword === values.confirmPassword, {
      path: ['confirmPassword'],
      message: 'The passwords do not match.',
    })
    .refine((values) => values.newPassword !== values.currentPassword, {
      path: ['newPassword'],
      message: 'The new password must differ from the current one.',
    });
}

export type ChangePasswordValues = z.infer<ReturnType<typeof changePasswordSchema>>;

/**
 * Sanitizes the `returnTo` query value: only an in-app path is accepted (no scheme, no
 * protocol-relative `//host`, no backslash tricks, never back to the auth pages), so the
 * sign-in page cannot be used as an open redirect.
 */
export function safeReturnTo(value: string | null | undefined, fallback = '/kanban'): string {
  if (value === null || value === undefined) return fallback;
  if (!value.startsWith('/') || value.startsWith('//') || value.includes('\\')) return fallback;
  const path = value.split(/[?#]/, 1)[0] ?? '';
  if (path === '/login' || path === '/change-password') return fallback;
  return value;
}
