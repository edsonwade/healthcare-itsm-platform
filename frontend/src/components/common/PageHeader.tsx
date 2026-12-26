import type { ReactNode } from 'react';
import { useT } from '@/lib/i18n';
import { cn } from '@/lib/utils';

export type PageHeaderProps = {
  title: string;
  description?: string;
  /** Page actions; at most one primary (terracotta) action per view. */
  actions?: ReactNode;
  className?: string;
};

/** Page title (the view's single h1), optional description and actions. */
export function PageHeader({ title, description, actions, className }: PageHeaderProps) {
  const t = useT();
  return (
    <header
      className={cn('flex flex-col gap-3 md:flex-row md:items-end md:justify-between', className)}
    >
      <div className="min-w-0">
        <h1 className="truncate font-display text-3xl font-light tracking-tight text-foreground">
          {t(title)}
        </h1>
        {description !== undefined ? (
          <p className="mt-1 text-sm text-muted-foreground">{t(description)}</p>
        ) : null}
      </div>
      {actions !== undefined ? (
        <div className="flex shrink-0 flex-wrap items-center gap-2">{actions}</div>
      ) : null}
    </header>
  );
}
