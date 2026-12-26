/**
 * The order the user gave the cards by dragging them up and down. It is a personal view
 * preference kept in this browser (the server has no card position); a new ticket, not yet
 * placed by hand, shows above the placed ones so it is not missed.
 */
import type { KanbanSort } from './types';

/** Ticket ids per column, in the order chosen by hand. */
export type ManualOrder = Partial<Record<string, string[]>>;

const storageKey = (sort: KanbanSort): string => `pitscc.kanban.order.${sort}`;

const isIdList = (value: unknown): value is string[] =>
  Array.isArray(value) && value.every((id) => typeof id === 'string');

export function readManualOrder(sort: KanbanSort): ManualOrder {
  try {
    const stored: unknown = JSON.parse(window.localStorage.getItem(storageKey(sort)) ?? '{}');
    if (typeof stored !== 'object' || stored === null) return {};
    return Object.fromEntries(Object.entries(stored).filter(([, ids]) => isIdList(ids)));
  } catch {
    return {};
  }
}

export function storeManualOrder(sort: KanbanSort, order: ManualOrder): void {
  try {
    window.localStorage.setItem(storageKey(sort), JSON.stringify(order));
  } catch {
    // Storage full or blocked: the order then lasts only while the board is open.
  }
}

/** Puts hand-placed cards in their chosen order, after the ones never placed. */
export function applyManualOrder<T extends { id: string }>(
  tickets: readonly T[],
  ids: readonly string[] | undefined,
): T[] {
  if (ids === undefined) return [...tickets];
  const position = new Map(ids.map((id, index) => [id, index]));
  return [...tickets].sort((a, b) => (position.get(a.id) ?? -1) - (position.get(b.id) ?? -1));
}

/** The column's ids after dropping `activeId` on the place of `overId`. */
export function moveId(ids: readonly string[], activeId: string, overId: string): string[] {
  const to = ids.indexOf(overId);
  if (to < 0 || !ids.includes(activeId)) return [...ids];
  const next = ids.filter((id) => id !== activeId);
  next.splice(to, 0, activeId);
  return next;
}
