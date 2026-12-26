import { RefreshCw, X } from 'lucide-react';
import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { Link, useSearchParams } from 'react-router';
import {
  EmptyState,
  ErrorState,
  LoadingSkeleton,
  PageHeader,
  TICKET_STATUS_META,
} from '@/components/common';
import { Button } from '@/components/ui/button';
import { useCanWrite, useUserTimeZone } from '@/features/tickets/api';
import { secondaryLinkClass, textLinkClass } from '@/features/tickets/components/linkStyles';
import type { TicketSummary } from '@/features/tickets/types';
import { isApiError } from '@/lib/api/apiError';
import { tr } from '@/lib/i18n';
import { useBoard, useMoveTicket } from '../api';
import { KanbanBoard } from '../components/KanbanBoard';
import { KanbanFiltersBar } from '../components/KanbanFiltersBar';
import { TransitionDialog } from '../components/TransitionDialog';
import { BOARD_STATUSES, moveControlId, needsReason } from '../lifecycle';
import { hasActiveKanbanFilters, kanbanFiltersToParams, parseKanbanFilters } from '../schemas';
import type { BoardStatus, KanbanFilters, MoveTicket } from '../types';
import { useKanbanLiveUpdates } from '../useKanbanLiveUpdates';

const LIVE_LABEL: Record<string, string> = {
  open: 'Live',
  connecting: 'Connecting…',
  reconnecting: 'Reconnecting…',
  stopped: 'Live updates off',
};

const errorText = (error: unknown): string =>
  isApiError(error) ? (error.detail ?? error.title) : tr('Try again.');

type PendingMove = { ticket: TicketSummary; target: 'RESOLVED' | 'REOPENED' };

/** The Kanban board, the main operational view (Doc §3.8): one column per lifecycle status. */
export function KanbanPage() {
  const [params, setParams] = useSearchParams();
  const filters = useMemo(() => parseKanbanFilters(params), [params]);
  const board = useBoard(filters);
  const live = useKanbanLiveUpdates();
  const canWrite = useCanWrite();
  const timeZone = useUserTimeZone();
  const [pendingMove, setPendingMove] = useState<PendingMove | null>(null);
  const [moveError, setMoveError] = useState<string | null>(null);
  const refocusId = useRef<string | null>(null);

  const { mutate } = useMoveTicket((error, { ticket }) =>
    setMoveError(
      `${ticket.easyVistaReference} ${tr('was moved back to')} ` +
        `${tr(TICKET_STATUS_META[ticket.status].label)}. ${errorText(error)}`,
    ),
  );

  const columns = filters.statuses.length > 0 ? filters.statuses : BOARD_STATUSES;
  const filtered = hasActiveKanbanFilters(filters);
  const changeFilters = (next: KanbanFilters) => setParams(kanbanFiltersToParams(next));

  const move = useCallback(
    (request: MoveTicket) => {
      setMoveError(null);
      refocusId.current = request.ticket.id;
      mutate(request);
    },
    [mutate],
  );

  const requestMove = useCallback(
    (ticket: TicketSummary, target: BoardStatus) => {
      if (needsReason(target)) setPendingMove({ ticket, target });
      else move({ ticket, target });
    },
    [move],
  );

  // A moved card is a new element in another column: give focus back to it if it was lost.
  useEffect(() => {
    if (refocusId.current === null) return;
    const focused = document.activeElement;
    if (focused !== null && focused !== document.body) {
      // Still on a card: it may be about to move. Anywhere else, the user has gone on.
      if (focused.closest('article') === null) refocusId.current = null;
      return;
    }
    const control = document.getElementById(moveControlId(refocusId.current));
    if (!(control instanceof HTMLSelectElement) || control.disabled) return;
    refocusId.current = null;
    control.focus();
  });

  return (
    <div className="flex flex-col gap-4 pt-3">
      <PageHeader
        title="Kanban"
        description="Every ticket you track, by status."
        actions={
          LIVE_LABEL[live] !== undefined ? (
            <span
              role="status"
              data-live={live}
              className="inline-flex items-center gap-1.5 text-xs text-muted-foreground"
            >
              <span
                aria-hidden="true"
                className={`size-2 rounded-full ${live === 'open' ? 'bg-emerald-500' : 'bg-amber-500'}`}
              />
              {tr(LIVE_LABEL[live])}
            </span>
          ) : undefined
        }
      />
      <KanbanFiltersBar filters={filters} onChange={changeFilters} />

      {moveError !== null ? (
        <div
          role="alert"
          className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-destructive/40 px-4 py-2 text-sm text-destructive"
        >
          <p>{moveError}</p>
          <div className="flex gap-1">
            <Button
              size="sm"
              variant="ghost"
              onClick={() => {
                setMoveError(null);
                void board.refetch();
              }}
            >
              <RefreshCw aria-hidden="true" className="size-4" />
              Reload board
            </Button>
            <Button size="sm" variant="ghost" onClick={() => setMoveError(null)}>
              <X aria-hidden="true" className="size-4" />
              Dismiss
            </Button>
          </div>
        </div>
      ) : null}

      {board.data !== undefined ? (
        <>
          {board.isError ? (
            <p role="alert" className="text-sm text-destructive">
              {tr('The board could not be refreshed and may be out of date.')}{' '}
              {errorText(board.error)}
            </p>
          ) : null}
          {board.data.hiddenOpen > 0 ? (
            <p role="note" className="text-sm text-muted-foreground">
              {board.data.hiddenOpen}{' '}
              {tr('more open tickets do not fit on the board. Filter it, or use the')}{' '}
              <Link to="/tickets" className={`${textLinkClass} underline`}>
                {tr('ticket list')}
              </Link>
              .
            </p>
          ) : null}
          {board.data.tickets.length === 0 ? (
            <EmptyState
              title={filtered ? 'No tickets match these filters' : 'No tickets yet'}
              description={
                filtered
                  ? 'Change or clear the filters to see more tickets.'
                  : 'Register the first ticket you received from EasyVista.'
              }
              action={
                !filtered && canWrite ? (
                  <Link to="/tickets/new" className={secondaryLinkClass}>
                    {tr('Register ticket')}
                  </Link>
                ) : undefined
              }
            />
          ) : (
            <KanbanBoard
              board={board.data}
              columns={columns}
              sort={filters.sort}
              canWrite={canWrite}
              timeZone={timeZone}
              onMove={requestMove}
            />
          )}
        </>
      ) : board.isError ? (
        <ErrorState
          title="Could not load the board"
          description={errorText(board.error)}
          onRetry={() => void board.refetch()}
        />
      ) : (
        <LoadingSkeleton rows={8} label="Loading the board…" className="glass-panel p-5" />
      )}

      {pendingMove !== null ? (
        <TransitionDialog
          ticket={pendingMove.ticket}
          target={pendingMove.target}
          onCancel={() => setPendingMove(null)}
          onConfirm={(values) => {
            setPendingMove(null);
            move({ ...pendingMove, ...values });
          }}
        />
      ) : null}
    </div>
  );
}
