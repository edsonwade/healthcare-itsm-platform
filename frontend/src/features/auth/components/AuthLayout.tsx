import type { ReactNode } from 'react';

/**
 * Frame for the sign-in and change-password screens (ADR-020): a slowly moving gradient with
 * mountains behind a glass card, the same whatever theme the app uses. `auth-scene` (globals.css)
 * gives the fields and buttons their colors on it.
 */
export function AuthLayout({ title, children }: { title: string; children: ReactNode }) {
  return (
    <div className="auth-scene flex min-h-screen items-center justify-center p-6 text-foreground">
      <main className="auth-card relative w-full max-w-sm p-8">
        <h1 className="text-center font-display text-xl font-light tracking-tight">{title}</h1>
        <div className="mt-6">{children}</div>
      </main>
    </div>
  );
}
