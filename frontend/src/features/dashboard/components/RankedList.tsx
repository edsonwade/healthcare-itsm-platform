import { useId } from 'react';

export type RankedItem = { key: string; label: string; count: number };

export type RankedListProps = {
  title: string;
  items: RankedItem[];
  emptyText: string;
};

/** Top entries with a proportional bar; the count is always shown as text. */
export function RankedList({ title, items, emptyText }: RankedListProps) {
  const headingId = useId();
  const max = Math.max(1, ...items.map((item) => item.count));
  return (
    <section aria-labelledby={headingId} className="glass-panel flex flex-col gap-3 p-4">
      <h2 id={headingId} className="font-display text-xl font-light text-foreground">
        {title}
      </h2>
      {items.length === 0 ? (
        <p className="text-sm text-muted-foreground">{emptyText}</p>
      ) : (
        <ol className="flex flex-col gap-2.5">
          {items.map((item) => (
            <li key={item.key} className="flex flex-col gap-1">
              <div className="flex items-baseline justify-between gap-3 text-sm">
                <span className="min-w-0 truncate text-foreground" title={item.label}>
                  {item.label}
                </span>
                <span className="shrink-0 tabular-nums text-muted-foreground">{item.count}</span>
              </div>
              <div aria-hidden="true" className="h-1.5 rounded-full bg-muted">
                <div
                  className="h-full rounded-full bg-foreground/60"
                  // Dynamic value: the bar length is data (react-typescript skill allows it).
                  style={{ width: `${(item.count / max) * 100}%` }}
                />
              </div>
            </li>
          ))}
        </ol>
      )}
    </section>
  );
}
