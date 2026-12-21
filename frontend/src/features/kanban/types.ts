import type { PriorityCode, TicketStatus } from '@/components/common';
import type { TicketSummary } from '@/features/tickets/types';

/** The board's columns: every lifecycle state except ARCHIVED (APPLICATION_ARCHITECTURE.md §3). */
export type BoardStatus = Exclude<TicketStatus, 'ARCHIVED'>;

export type KanbanSort = 'urgency' | 'deadline' | 'received';

/** Board filters as kept in the URL search params. */
export type KanbanFilters = {
  q: string;
  priorities: PriorityCode[];
  /** Columns to show; empty = all of them. */
  statuses: BoardStatus[];
  sort: KanbanSort;
};

/** The part of the filters the server applies (and the board query depends on). */
export type BoardQuery = Pick<KanbanFilters, 'q' | 'priorities'>;

/** Everything on the board, plus how many tickets were left out by the loading limits. */
export type Board = {
  tickets: TicketSummary[];
  hiddenOpen: number;
  hiddenResolved: number;
};

/** Body of `POST /tickets/{id}/status-transitions` (backend `StatusTransitionRequest`). */
export type StatusTransitionRequest = {
  target: BoardStatus;
  reason?: string;
  note?: string;
  version: number;
};

export type MoveTicket = {
  /** The ticket as it was before the move (restored if the server refuses it). */
  ticket: TicketSummary;
  target: BoardStatus;
  reason?: string;
  note?: string;
};
