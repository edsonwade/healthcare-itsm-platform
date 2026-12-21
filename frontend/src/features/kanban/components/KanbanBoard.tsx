import {
  DndContext,
  DragOverlay,
  KeyboardSensor,
  MouseSensor,
  TouchSensor,
  useSensor,
  useSensors,
  type DragEndEvent,
} from '@dnd-kit/core';
import { useId, useMemo, useState } from 'react';
import { createPortal } from 'react-dom';
import { Link } from 'react-router';
import { TICKET_STATUS_META } from '@/components/common';
import { textLinkClass } from '@/features/tickets/components/linkStyles';
import type { TicketSummary } from '@/features/tickets/types';
import { useMovingTicketIds, useSlaSortKeys } from '../api';
import {
  announcements,
  columnCollision,
  columnCoordinates,
  screenReaderInstructions,
} from '../dnd';
import { canMove, isBoardStatus } from '../lifecycle';
import { sortTickets } from '../ordering';
import type { Board, BoardStatus, KanbanSort } from '../types';
import { useNow } from '../useNow';
import { KanbanColumn } from './KanbanColumn';
import { TicketCard, TicketCardPreview } from './TicketCard';

export type KanbanBoardProps = {
  board: Board;
  /** Columns to show, in order. */
  columns: readonly BoardStatus[];
  sort: KanbanSort;
  canWrite: boolean;
  timeZone: string;
  onMove: (ticket: TicketSummary, target: BoardStatus) => void;
};

/** The columns and everything about dragging; what a move does is up to `onMove`. */
export function KanbanBoard({
  board,
  columns,
  sort,
  canWrite,
  timeZone,
  onMove,
}: KanbanBoardProps) {
  const selectorId = useId();
  const now = useNow();
  const movingIds = useMovingTicketIds();
  const [draggedId, setDraggedId] = useState<string | null>(null);
  const [chosenColumn, setChosenColumn] = useState<BoardStatus>('NEW');
  const mobileColumn = columns.includes(chosenColumn) ? chosenColumn : columns[0];

  const visible = useMemo(
    () => board.tickets.filter(({ status }) => isBoardStatus(status) && columns.includes(status)),
    [board.tickets, columns],
  );
  // Sorted ids: the order the server lists tickets in must not restart the SLA observers.
  const ids = useMemo(() => visible.map(({ id }) => id).sort(), [visible]);
  const sortKeys = useSlaSortKeys(ids);
  const ordered = useMemo(
    () => sortTickets(visible, new Map(sortKeys.map(({ ticketId, key }) => [ticketId, key])), sort),
    [visible, sortKeys, sort],
  );
  const dragged = ordered.find(({ id }) => id === draggedId);

  const sensors = useSensors(
    // A few pixels first, so clicking the link or the menu on a card is still a click.
    useSensor(MouseSensor, { activationConstraint: { distance: 6 } }),
    // Long press, so a swipe still scrolls.
    useSensor(TouchSensor, { activationConstraint: { delay: 250, tolerance: 6 } }),
    useSensor(KeyboardSensor, { coordinateGetter: columnCoordinates }),
  );

  const onDragEnd = ({ active, over }: DragEndEvent) => {
    setDraggedId(null);
    const ticket = board.tickets.find(({ id }) => id === active.id);
    if (ticket === undefined || over === null || !isBoardStatus(over.id)) return;
    if (canMove(ticket.status, over.id)) onMove(ticket, over.id);
  };

  return (
    <DndContext
      sensors={sensors}
      collisionDetection={columnCollision}
      accessibility={{ announcements, screenReaderInstructions }}
      onDragStart={({ active }) => setDraggedId(String(active.id))}
      onDragCancel={() => setDraggedId(null)}
      onDragEnd={onDragEnd}
    >
      <div className="flex flex-col gap-1 md:hidden">
        <label htmlFor={selectorId} className="text-xs font-medium text-muted-foreground">
          Column
        </label>
        <select
          id={selectorId}
          value={mobileColumn}
          onChange={(event) => setChosenColumn(event.target.value as BoardStatus)}
          className="h-10 rounded-md border border-input bg-background px-2 text-sm text-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring"
        >
          {columns.map((status) => (
            <option key={status} value={status}>
              {TICKET_STATUS_META[status].label}
            </option>
          ))}
        </select>
      </div>

      <div className="flex flex-col gap-3 md:flex-row md:items-start md:overflow-x-auto md:p-0.5">
        {columns.map((status) => {
          const tickets = ordered.filter((ticket) => ticket.status === status);
          const hidden = status === 'RESOLVED' ? board.hiddenResolved : 0;
          return (
            <KanbanColumn
              key={status}
              status={status}
              count={tickets.length + hidden}
              acceptsDrop={dragged === undefined ? null : canMove(dragged.status, status)}
              selectedOnMobile={status === mobileColumn}
              footer={
                hidden > 0 ? (
                  <p className="text-xs text-muted-foreground">
                    Showing the {tickets.length} most recently updated.{' '}
                    <Link to="/tickets?status=RESOLVED" className={`${textLinkClass} underline`}>
                      All resolved tickets
                    </Link>
                  </p>
                ) : null
              }
            >
              {tickets.map((ticket) => (
                <li key={ticket.id}>
                  <TicketCard
                    ticket={ticket}
                    now={now}
                    timeZone={timeZone}
                    canWrite={canWrite}
                    moving={movingIds.has(ticket.id)}
                    onMove={onMove}
                  />
                </li>
              ))}
            </KanbanColumn>
          );
        })}
      </div>

      {/* In the body: glass panels (backdrop-filter) would offset a fixed-position overlay. */}
      {createPortal(
        <DragOverlay dropAnimation={null}>
          {dragged !== undefined ? <TicketCardPreview ticket={dragged} /> : null}
        </DragOverlay>,
        document.body,
      )}
    </DndContext>
  );
}
