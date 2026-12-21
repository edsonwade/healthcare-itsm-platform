import type { TicketStatus } from '@/components/common';
import type { BoardStatus } from './types';

/*
 * The ticket lifecycle as the board needs it (APPLICATION_ARCHITECTURE.md §3, backend
 * TicketLifecycle). The ticket list does not carry `allowedTargets`, so the table is mirrored here
 * to offer only valid drops; the server stays authoritative and answers 409 to anything else.
 */

export const BOARD_STATUSES: readonly BoardStatus[] = [
  'NEW',
  'TO_DO',
  'IN_PROGRESS',
  'WAITING',
  'RESOLVED',
  'REOPENED',
];

const TARGETS: Record<BoardStatus, readonly BoardStatus[]> = {
  NEW: ['TO_DO', 'IN_PROGRESS', 'WAITING', 'RESOLVED'],
  TO_DO: ['IN_PROGRESS', 'WAITING', 'RESOLVED'],
  IN_PROGRESS: ['TO_DO', 'WAITING', 'RESOLVED'],
  WAITING: ['TO_DO', 'IN_PROGRESS', 'RESOLVED'],
  RESOLVED: ['REOPENED'],
  REOPENED: ['IN_PROGRESS', 'WAITING', 'RESOLVED'],
};

export function isBoardStatus(value: unknown): value is BoardStatus {
  return (BOARD_STATUSES as readonly unknown[]).includes(value);
}

/** Columns a ticket in `from` can move to (none for ARCHIVED). */
export function boardTargets(from: TicketStatus): readonly BoardStatus[] {
  return from === 'ARCHIVED' ? [] : TARGETS[from];
}

export function canMove(from: TicketStatus, to: BoardStatus): boolean {
  return boardTargets(from).includes(to);
}

/** DOM id of a card's "Move to" menu, which gets focus back after the card changes column. */
export const moveControlId = (ticketId: string): string => `kanban-move-${ticketId}`;

/** Moves that ask for a summary or reason first (enterprise-ui-ux skill). */
export function needsReason(target: BoardStatus): target is 'RESOLVED' | 'REOPENED' {
  return target === 'RESOLVED' || target === 'REOPENED';
}
