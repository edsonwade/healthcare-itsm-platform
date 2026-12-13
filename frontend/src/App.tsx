import { cn } from '@/lib/utils';

/** Placeholder shell until the layout and Kanban home screen are implemented. */
export function App() {
  return (
    <main className={cn('flex min-h-screen items-center justify-center bg-background p-6')}>
      <section
        aria-labelledby="app-title"
        className="w-full max-w-lg rounded-lg border bg-card p-8 text-card-foreground"
      >
        <h1 id="app-title" className="text-2xl font-semibold">
          IT Support Command Center
        </h1>
        <p className="mt-2 text-muted-foreground">
          Frontend skeleton is running. Feature screens will be added in later tasks.
        </p>
      </section>
    </main>
  );
}
