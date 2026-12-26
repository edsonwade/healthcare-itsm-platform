import { useDroppable } from '@dnd-kit/core';
import { useId, type ReactNode } from 'react';
import { TICKET_STATUS_META } from '@/components/common';
import { useT } from '@/lib/i18n';
import { cn } from '@/lib/utils';
import type { BoardStatus } from '../types';

export type KanbanColumnProps = {
  status: BoardStatus;
  count: number;
  /** While a card is dragged: whether it may be dropped here; null when nothing is dragged. */
  acceptsDrop: boolean | null;
  /** Below 768 px one column is shown at a time: this is the chosen one. */
  selectedOnMobile: boolean;
  footer?: ReactNode;
  /** The cards, as list items. */
  children: ReactNode;
};

export function KanbanColumn({
  status,
  count,
  acceptsDrop,
  selectedOnMobile,
  footer,
  children,
}: KanbanColumnProps) {
  const titleId = useId();
  const { setNodeRef, isOver } = useDroppable({ id: status });
  const { label, icon: Icon } = TICKET_STATUS_META[status];
  const t = useT();

  return (
    <section
      ref={setNodeRef}
      aria-labelledby={titleId}
      data-kanban-column={status}
      className={cn(
        'glass-panel min-w-0 flex-col gap-3 p-2.5 md:flex md:w-72 md:shrink-0 xl:w-auto xl:flex-1 xl:shrink xl:basis-0',
        selectedOnMobile ? 'flex' : 'hidden',
        acceptsDrop === false && 'opacity-60',
        acceptsDrop === true && 'ring-1 ring-ring',
        isOver && 'bg-accent ring-2',
      )}
    >
      <div className="flex items-center justify-between gap-2">
        <h2 id={titleId} className="flex min-w-0 items-center gap-2 text-sm font-medium">
          <Icon aria-hidden="true" className="size-4 shrink-0 text-muted-foreground" />
          {t(label)}
        </h2>
        <span className="rounded-full bg-muted px-2 font-mono text-xs tabular-nums text-muted-foreground">
          {count}
          <span className="sr-only"> {t(count === 1 ? 'ticket' : 'tickets')}</span>
        </span>
      </div>
      {count === 0 ? (
        <p className="rounded-lg border border-dashed px-3 py-6 text-center text-xs text-muted-foreground">
          {t('No tickets')}
        </p>
      ) : (
        <ul className="flex flex-col gap-2 [scrollbar-width:thin] md:max-h-[70vh] md:overflow-y-auto">
          {children}
        </ul>
      )}
      {footer}
    </section>
  );
}
