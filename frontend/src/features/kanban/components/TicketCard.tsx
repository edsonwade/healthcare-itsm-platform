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
import { useNow } from '../useNow';
import type { CardDragData, CardDropData } from '../dnd';
import { boardTargets, moveControlId } from '../lifecycle';
import type { BoardStatus } from '../types';

const cardClass = (extra: string) =>
  cn(
    'flex flex-col gap-1.5 rounded-lg border border-foreground/8 bg-card/70 p-3 text-sm text-foreground backdrop-blur-sm transition-colors duration-150 hover:border-foreground/20',
    extra,
  );

type LiveDetailsProps = { ticket: TicketSummary; timeZone: string };

/** Elapsed time and the live SLA countdown of the current cycle. */
function LiveDetails({ ticket, timeZone }: LiveDetailsProps) {
  const now = useNow();
  const sla = useTicketSla(ticket.id);
  const current = sla.data?.current ?? null;
  const elapsedSeconds = Math.floor((now - new Date(ticket.receivedAt).getTime()) / 1000);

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
          aria-label={`${tr('Retry loading the SLA of')} ${ticket.easyVistaReference}`}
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
      <span className="text-xs text-muted-foreground">
        {tr('Open for')} {formatDuration(elapsedSeconds)}
      </span>
      {countdown}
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
      {canWrite ? (
        <button
          ref={setActivatorNodeRef}
          type="button"
          {...attributes}
          aria-label={`${tr('Drag')} ${ticket.easyVistaReference}`}
          className="sr-only focus-visible:not-sr-only focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring"
        >
          <GripVertical aria-hidden="true" className="size-4" />
        </button>
      ) : null}
      <div className="flex items-baseline gap-1.5">
        <Link
          to={`/tickets/${ticket.id}`}
          draggable={false}
          className="shrink-0 text-xs font-medium text-brand hover:underline"
        >
          {ticket.easyVistaReference}
        </Link>
        <span className="line-clamp-2 break-words font-medium text-foreground">
          {ticket.subject}
        </span>
      </div>
      <div className="flex items-center gap-2">
        <PriorityBadge priority={ticket.priorityCode} />
        <div className="ml-auto min-w-0 [&_[data-sla-state]]:flex-wrap [&_[data-sla-state]]:whitespace-normal [&_[data-sla-state]]:rounded-md [&_[data-sla-state]]:text-xs">
          <LiveDetails ticket={ticket} timeZone={timeZone} />
        </div>
      </div>
      {canWrite ? (
        <select
          id={moveControlId(ticket.id)}
          aria-label={`${tr('Move')} ${ticket.easyVistaReference} ${tr('to')}`}
          disabled={moving}
          value=""
          onMouseDown={keepFromDragging}
          onTouchStart={keepFromDragging}
          onChange={(event) => onMove(ticket, event.target.value as BoardStatus)}
          className="sr-only focus:not-sr-only h-8 w-full rounded-md border border-input bg-background px-1 text-xs text-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring"
        >
          <option value="" disabled>
            {tr(moving ? 'Moving…' : 'Move to…')}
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
    <div className={cardClass('cursor-grabbing shadow-lg ring-2 ring-foreground/30')}>
      <p className="line-clamp-2 break-words font-medium">{ticket.subject}</p>
      <PriorityBadge priority={ticket.priorityCode} />
    </div>
  );
}
