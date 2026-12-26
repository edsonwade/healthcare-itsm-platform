import { tr } from '@/lib/i18n';

/** Labelled numbers side by side. */
export function Counts({ items }: { items: readonly { label: string; value: number }[] }) {
  return (
    <dl className="grid grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-6">
      {items.map(({ label, value }) => (
        <div key={label} className="glass-panel flex flex-col gap-1 p-4">
          <dt className="text-xs font-medium text-muted-foreground">{tr(label)}</dt>
          <dd className="font-display text-3xl font-light tabular-nums text-foreground">
            {value.toLocaleString('en')}
          </dd>
        </div>
      ))}
    </dl>
  );
}
