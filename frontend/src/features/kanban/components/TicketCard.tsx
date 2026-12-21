import { useDraggable } from '@dnd-kit/core';
import { GripVertical } from 'lucide-react';
import { memo, type ReactNode, type SyntheticEvent } from 'react';
import { Link } from 'react-router';
import {
  PriorityBadge,
  SlaCountdown,
  TICKET_STATUS_META,
  type PriorityCode,
} from '@/components/common';
import { useTicketSla } from '@/features/sla/api';
import { SLA_SETTINGS_HREF } from '@/features/sla/components/TicketSlaCountdown';
import { textLinkClass } from '@/features/tickets/components/linkStyles';
import type { TicketSummary } from '@/features/tickets/types';
import { formatDuration } from '@/lib/time';
import { cn } from '@/lib/utils';
import type { CardDragData } from '../dnd';
import { boardTargets, moveControlId } from '../lifecycle';
import type { BoardStatus } from '../types';

const PRIORITY_EDGE: Record<PriorityCode, string> = {
  P1: 'border-l-priority-p1',
  P2: 'border-l-priority-p2',
  P3: 'border-l-priority-p3',
  P4: 'border-l-priority-p4',
  P5: 'border-l-priority-p5',
};

const cardClass = (ticket: TicketSummary, extra: string) =>
  cn(
    'flex flex-col gap-2 rounded-lg border border-l-4 border-border bg-card p-3 text-sm text-card-foreground',
    PRIORITY_EDGE[ticket.priorityCode],
    extra,
  );

const secondsBetween = (fromIso: string, toMs: number): number =>
  Math.max(0, (toMs - Date.parse(fromIso)) / 1000);

type LiveDetailsProps = { ticket: TicketSummary; now: number; timeZone: string };

/** Elapsed time and the live SLA countdown of the current cycle. */
function LiveDetails({ ticket, now, timeZone }: LiveDetailsProps) {
  const sla = useTicketSla(ticket.id);
  const current = sla.data?.current ?? null;

  let elapsed: string | null = null;
  if (ticket.status !== 'RESOLVED') {
    elapsed = `Open for ${formatDuration(secondsBetween(ticket.receivedAt, now))}`;
  } else if (current !== null && current.resolvedAt !== null) {
    const seconds = secondsBetween(ticket.receivedAt, Date.parse(current.resolvedAt));
    elapsed = `Resolved after ${formatDuration(seconds)}`;
  }

  let countdown: ReactNode;
  if (sla.data !== undefined) {
    countdown = (
      <SlaCountdown
        state={current?.state ?? 'NOT_CONFIGURED'}
        remainingSeconds={current?.remainingSeconds ?? null}
        paused={current?.paused ?? false}
        clockRunning={sla.data.clockRunning}
        timingMode={current?.timingMode ?? null}
        serverTime={sla.data.serverTime}
        nextWorkingTransitionAt={sla.data.nextWorkingTransitionAt}
        receivedAt={sla.dataUpdatedAt}
        onTransition={() => void sla.refetch()}
        settingsHref={SLA_SETTINGS_HREF}
        timeZone={timeZone}
      />
    );
  } else if (sla.isError) {
    // Compact on purpose: one failing endpoint must not fill the board with error panels.
    countdown = (
      <span className="text-xs text-destructive">
        SLA could not be loaded.{' '}
        <button
          type="button"
          className={cn(textLinkClass, 'underline')}
          aria-label={`Retry loading the SLA of ${ticket.easyVistaReference}`}
          onClick={() => void sla.refetch()}
        >
          Retry
        </button>
      </span>
    );
  } else {
    countdown = <span className="text-xs text-muted-foreground">Loading SLA…</span>;
  }

  return (
    <>
      {elapsed !== null ? (
        <p className="font-mono text-xs tabular-nums text-muted-foreground">{elapsed}</p>
      ) : null}
      {/* Columns can be narrower than a badge: it wraps, so the overdue time is never cut off. */}
      <div className="min-w-0 [&_[data-sla-state]]:flex-wrap [&_[data-sla-state]]:whitespace-normal [&_[data-sla-state]]:rounded-lg">
        {countdown}
      </div>
    </>
  );
}

export type TicketCardProps = LiveDetailsProps & {
  /** False for read-only users: no handle, no move menu. */
  canWrite: boolean;
  /** A move of this ticket is still being saved. */
  moving: boolean;
  onMove: (ticket: TicketSummary, target: BoardStatus) => void;
};

/** Pressing the menu opens it; it must not also start dragging the card behind it. */
const keepFromDragging = (event: SyntheticEvent) => event.stopPropagation();

/**
 * One ticket on the board. It is dragged from anywhere on the card with the mouse or by long
 * press, and from the handle with the keyboard; the "Move to" menu does the same without dragging.
 */
export const TicketCard = memo(function TicketCard({
  ticket,
  now,
  timeZone,
  canWrite,
  moving,
  onMove,
}: TicketCardProps) {
  const { setNodeRef, setActivatorNodeRef, attributes, listeners, isDragging } = useDraggable({
    id: ticket.id,
    data: {
      status: ticket.status,
      reference: ticket.easyVistaReference,
    } satisfies CardDragData,
    disabled: !canWrite || moving,
  });

  return (
    <article
      ref={setNodeRef}
      aria-label={`${ticket.easyVistaReference} ${ticket.subject}`}
      aria-busy={moving}
      className={cardClass(
        ticket,
        cn(
          canWrite && !moving && 'cursor-grab',
          moving && 'opacity-70',
          isDragging && 'opacity-40',
        ),
      )}
      {...listeners}
    >
      <div className="flex items-start justify-between gap-2">
        {/* draggable off: the browser's own link dragging would replace the card's. */}
        <Link
          to={`/tickets/${ticket.id}`}
          draggable={false}
          className={cn(textLinkClass, 'break-all font-mono text-xs')}
        >
          {ticket.easyVistaReference}
        </Link>
        {canWrite ? (
          <button
            ref={setActivatorNodeRef}
            type="button"
            {...attributes}
            aria-label={`Drag ${ticket.easyVistaReference}`}
            className="-mr-1 -mt-1 cursor-grab rounded-sm p-1 text-muted-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring"
          >
            <GripVertical aria-hidden="true" className="size-4" />
          </button>
        ) : null}
      </div>
      <p className="line-clamp-3 break-words">{ticket.subject}</p>
      <div>
        <PriorityBadge priority={ticket.priorityCode} />
      </div>
      <LiveDetails ticket={ticket} now={now} timeZone={timeZone} />
      {canWrite ? (
        <select
          id={moveControlId(ticket.id)}
          aria-label={`Move ${ticket.easyVistaReference} to`}
          disabled={moving}
          value=""
          onMouseDown={keepFromDragging}
          onTouchStart={keepFromDragging}
          onChange={(event) => onMove(ticket, event.target.value as BoardStatus)}
          className="h-8 w-full rounded-md border border-input bg-background px-1 text-xs text-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring"
        >
          <option value="" disabled>
            {moving ? 'Moving…' : 'Move to…'}
          </option>
          {boardTargets(ticket.status).map((target) => (
            <option key={target} value={target}>
              {TICKET_STATUS_META[target].label}
            </option>
          ))}
        </select>
      ) : null}
    </article>
  );
});

/** The copy that follows the pointer; the real card stays in its column until the drop. */
export function TicketCardPreview({ ticket }: { ticket: TicketSummary }) {
  return (
    <div className={cardClass(ticket, 'cursor-grabbing shadow-lg')}>
      <span className="font-mono text-xs font-medium">{ticket.easyVistaReference}</span>
      <p className="line-clamp-3 break-words">{ticket.subject}</p>
      <div>
        <PriorityBadge priority={ticket.priorityCode} />
      </div>
    </div>
  );
}
