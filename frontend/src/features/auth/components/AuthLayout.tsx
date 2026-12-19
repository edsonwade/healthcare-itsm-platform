import type { ReactNode } from 'react';

/**
 * Frame for the sign-in and change-password screens: always the warm sand palette (ADR-018),
 * whatever theme the app uses.
 */
export function AuthLayout({ title, children }: { title: string; children: ReactNode }) {
  return (
    <div className="theme-sand flex min-h-screen items-center justify-center bg-background p-6 text-foreground">
      <main className="glass-panel w-full max-w-sm p-8">
        <p className="text-xs font-medium uppercase tracking-widest text-muted-foreground">
          IT Support Command Center
        </p>
        <h1 className="mt-2 font-display text-3xl font-light tracking-tight">{title}</h1>
        <div className="mt-6">{children}</div>
      </main>
    </div>
  );
}
