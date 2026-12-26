import { useDraggable, useDroppable } from '@dnd-kit/core';
import { GripVertical } from 'lucide-react';
import { memo, type ReactNode, type SyntheticEvent } from 'react';
import { Link } from 'react-router';
import { PriorityBadge, SlaCountdown, TICKET_STATUS_META } from '@/components/common';
import { useTicketSla } from '@/features/sla/api';
import { SLA_SETTINGS_HREF } from '@/features/sla/components/TicketSlaCountdown';
import { textLinkClass } from '@/features/tickets/components/linkStyles';
import type { TicketSummary } from '@/features/tickets/types';
import { tr } from '@/lib/i18n';
import { formatDuration } from '@/lib/time';
import { cn } from '@/lib/utils';
import type { CardDragData, CardDropData } from '../dnd';
import { boardTargets, moveControlId } from '../lifecycle';
import type { BoardStatus } from '../types';

const cardClass = (extra: string) =>
  cn('flex flex-col gap-3 rounded-xl bg-muted p-4 text-sm text-foreground', extra);

const secondsBetween = (fromIso: string, toMs: number): number =>
  Math.max(0, (toMs - Date.parse(fromIso)) / 1000);

type LiveDetailsProps = { ticket: TicketSummary; now: number; timeZone: string };

/** Elapsed time and the live SLA countdown of the current cycle. */
function LiveDetails({ ticket, now, timeZone }: LiveDetailsProps) {
  const sla = useTicketSla(ticket.id);
  const current = sla.data?.current ?? null;

  let elapsed: string | null = null;
  if (ticket.status !== 'RESOLVED') {
    elapsed = `${tr('Open for')} ${formatDuration(secondsBetween(ticket.receivedAt, now))}`;
  } else if (current !== null && current.resolvedAt !== null) {
    const seconds = secondsBetween(ticket.receivedAt, Date.parse(current.resolvedAt));
    elapsed = `${tr('Resolved after')} ${formatDuration(seconds)}`;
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
        {tr('SLA could not be loaded.')}{' '}
        <button
          type="button"
          className={cn(textLinkClass, 'underline')}
          aria-label={`Retry loading the SLA of ${ticket.easyVistaReference}`}
          onClick={() => void sla.refetch()}
        >
          {tr('Retry')}
        </button>
      </span>
    );
  } else {
    countdown = <span className="text-xs text-muted-foreground">{tr('Loading SLA…')}</span>;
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

  // The card is also a place: another card of its column can be dropped here.
  const { setNodeRef: setDropRef, isOver } = useDroppable({
    id: ticket.id,
    data: {
      cardStatus: ticket.status,
      reference: ticket.easyVistaReference,
    } satisfies CardDropData,
    disabled: !canWrite,
  });

  return (
    <article
      ref={(node) => {
        setNodeRef(node);
        setDropRef(node);
      }}
      aria-label={`${ticket.easyVistaReference} ${ticket.subject}`}
      aria-busy={moving}
      className={cardClass(
        cn(
          canWrite && !moving && 'cursor-grab',
          moving && 'opacity-70',
          isDragging && 'opacity-40',
          isOver && !isDragging && 'ring-2 ring-brand',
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
      {ticket.requesterName ? (
        <p className="break-words text-muted-foreground">{ticket.requesterName}</p>
      ) : null}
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
          // From 768 px up the card is dragged; the menu stays for keyboard and screen readers.
          className="h-8 w-full rounded-md border border-input bg-background px-1 text-xs text-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring md:sr-only md:focus:not-sr-only"
        >
          <option value="" disabled>
            {moving ? 'Moving…' : 'Move to…'}
          </option>
          {boardTargets(ticket.status).map((target) => (
            <option key={target} value={target}>
              {tr(TICKET_STATUS_META[target].label)}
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
    <div className={cardClass('cursor-grabbing shadow-lg ring-2 ring-brand')}>
      <span className="font-mono text-xs font-medium">{ticket.easyVistaReference}</span>
      <p className="line-clamp-3 break-words">{ticket.subject}</p>
      <div>
        <PriorityBadge priority={ticket.priorityCode} />
      </div>
    </div>
  );
}
