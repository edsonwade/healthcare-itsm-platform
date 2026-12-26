import { Inbox, type LucideIcon } from 'lucide-react';
import type { ReactNode } from 'react';
import { useT } from '@/lib/i18n';
import { cn } from '@/lib/utils';

export type EmptyStateProps = {
  title: string;
  description?: string;
  /** The next action the user can take (e.g. a "Quick register" button). */
  action?: ReactNode;
  icon?: LucideIcon;
  className?: string | undefined;
};

/** Empty data view: says what is missing and offers the next action. */
export function EmptyState({
  title,
  description,
  action,
  icon: Icon = Inbox,
  className,
}: EmptyStateProps) {
  const t = useT();
  return (
    <div
      className={cn(
        'flex flex-col items-center justify-center gap-3 rounded-xl border border-dashed px-6 py-10 text-center',
        className,
      )}
    >
      <Icon aria-hidden="true" className="size-8 text-muted-foreground" />
      <p className="font-display text-lg font-light text-foreground">{t(title)}</p>
      {description !== undefined ? (
        <p className="max-w-md text-sm text-muted-foreground">{t(description)}</p>
      ) : null}
      {action !== undefined ? <div className="mt-1">{action}</div> : null}
    </div>
  );
}
