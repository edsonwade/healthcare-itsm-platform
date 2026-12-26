import type { ReactNode } from 'react';

/**
 * Frame for the sign-in and change-password screens (ADR-020): a slowly moving gradient with
 * mountains behind a glass card, the same whatever theme the app uses. `auth-scene` (globals.css)
 * gives the fields and buttons their colors on it.
 */
export function AuthLayout({ title, children }: { title: string; children: ReactNode }) {
  return (
    <div className="theme-sand auth-scene relative flex min-h-screen items-center justify-center overflow-hidden p-6 text-foreground">
      <svg
        aria-hidden="true"
        viewBox="0 0 1440 420"
        preserveAspectRatio="none"
        className="pointer-events-none absolute bottom-0 left-0 h-1/2 w-[110%]"
      >
        <path
          className="auth-peak-far"
          d="M0 270L190 120L360 250L570 60L810 270L1020 140L1250 255L1525 105V420H0Z"
        />
        <path
          className="auth-peak-middle"
          d="M0 340L150 215L380 330L640 190L930 345L1180 225L1525 340V420H0Z"
        />
        <path
          className="auth-peak-near"
          d="M0 395L260 300L520 385L800 295L1070 390L1290 320L1525 385V420H0Z"
        />
      </svg>
      <main className="auth-card relative w-full max-w-md p-10">
        <p className="text-xs font-medium uppercase tracking-widest text-muted-foreground">
          IT Support Command Center
        </p>
        <h1 className="mt-2 font-display text-4xl font-light tracking-tight">{title}</h1>
        <div className="mt-8">{children}</div>
      </main>
    </div>
  );
}
