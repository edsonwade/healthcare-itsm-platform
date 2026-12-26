import type { ReactNode } from 'react';
import { tr } from '@/lib/i18n';
import { formatDateTime, formatDuration } from '@/lib/time';

/* Small pieces shared by the resolution timeline and the reopened tickets page. */

/** One term of a `<dl>`. */
export function Term({ label, children }: { label: string; children: ReactNode }) {
  return (
    <div className="flex flex-col gap-0.5">
      <dt className="text-xs font-medium text-muted-foreground">{tr(label)}</dt>
      <dd className="text-sm text-foreground">{children}</dd>
    </div>
  );
}

export function When({ iso, timeZone }: { iso: string; timeZone: string }) {
  return <time dateTime={iso}>{formatDateTime(iso, timeZone)}</time>;
}

export function Duration({ seconds }: { seconds: number }) {
  return <span className="font-mono tabular-nums">{formatDuration(seconds)}</span>;
}
