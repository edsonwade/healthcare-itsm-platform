import { useId } from 'react';
import { tr } from '@/lib/i18n';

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
        {tr(title)}
      </h2>
      {items.length === 0 ? (
        <p className="text-sm text-muted-foreground">{tr(emptyText)}</p>
      ) : (
        <ol className="flex flex-col gap-2.5">
          {items.map((item, index) => (
            <li key={item.key} className="flex items-center gap-3 border-b py-2 last:border-b-0">
              {/* Drawn by CSS, so the item's text stays just its label and count. */}
              <span
                aria-hidden="true"
                data-rank={`#${index + 1}`}
                className="w-7 shrink-0 text-sm font-semibold before:content-[attr(data-rank)]"
              />
              <div className="flex min-w-0 flex-1 flex-col gap-2">
                <div className="flex items-baseline justify-between gap-3 text-sm">
                  <span className="min-w-0 truncate text-foreground" title={item.label}>
                    {item.label}
                  </span>
                  <span className="shrink-0 font-semibold tabular-nums text-brand">
                    {item.count}
                  </span>
                </div>
                <div aria-hidden="true" className="h-2 rounded-full bg-muted">
                  <div
                    className="h-full rounded-full bg-brand"
                    // Dynamic value: the bar length is data (react-typescript skill allows it).
                    style={{ width: `${(item.count / max) * 100}%` }}
                  />
                </div>
              </div>
            </li>
          ))}
        </ol>
      )}
    </section>
  );
}
