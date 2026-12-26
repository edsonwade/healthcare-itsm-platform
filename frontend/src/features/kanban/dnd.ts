import {
  KeyboardCode,
  pointerWithin,
  rectIntersection,
  type Active,
  type Announcements,
  type ClientRect,
  type CollisionDetection,
  type KeyboardCoordinateGetter,
  type ScreenReaderInstructions,
} from '@dnd-kit/core';
import { TICKET_STATUS_META, type TicketStatus } from '@/components/common';
import { canMove, isBoardStatus } from './lifecycle';

/** What a draggable card tells dnd-kit about itself. */
export type CardDragData = { status: TicketStatus; reference: string };

/** What a card tells dnd-kit as a place where another card of its column can be dropped. */
export type CardDropData = { cardStatus: TicketStatus; reference: string };

const dragData = (active: Active): CardDragData | undefined =>
  active.data.current as CardDragData | undefined;

const dropData = (data: unknown): CardDropData | undefined =>
  typeof data === 'object' && data !== null && 'cardStatus' in data
    ? (data as CardDropData)
    : undefined;

function accepts(active: Active, columnId: unknown): boolean {
  const data = dragData(active);
  return data !== undefined && isBoardStatus(columnId) && canMove(data.status, columnId);
}

/**
 * Only the columns the lifecycle allows can receive the card. With a pointer it is the column
 * under it (dropping between columns cancels); with the keyboard, the column the card overlaps.
 */
export const columnCollision: CollisionDetection = (args) => {
  const detect = args.pointerCoordinates === null ? rectIntersection : pointerWithin;
  // A card of the same column under the dragged one means "take this place".
  const status = dragData(args.active)?.status;
  const siblings = args.droppableContainers.filter(
    ({ id, data }) => id !== args.active.id && dropData(data.current)?.cardStatus === status,
  );
  const place = detect({ ...args, droppableContainers: siblings });
  if (place.length > 0) return place;

  const droppableContainers = args.droppableContainers.filter(({ id }) => accepts(args.active, id));
  return detect({ ...args, droppableContainers });
};

const centerX = (rect: ClientRect): number => rect.left + rect.width / 2;

const directionOf = (code: string): -1 | 0 | 1 => {
  if (code === (KeyboardCode.Right as string)) return 1;
  if (code === (KeyboardCode.Left as string)) return -1;
  return 0;
};

const verticalDirectionOf = (code: string): -1 | 0 | 1 => {
  if (code === (KeyboardCode.Down as string)) return 1;
  if (code === (KeyboardCode.Up as string)) return -1;
  return 0;
};

/**
 * Keyboard path: Up/Down jump to the next card of the same column, Left/Right to the next column
 * that accepts the card, instead of moving by pixels.
 */
export const columnCoordinates: KeyboardCoordinateGetter = (event, { context }) => {
  const vertical = verticalDirectionOf(event.code);
  if (vertical !== 0) {
    event.preventDefault();
    const { active, collisionRect, droppableContainers, droppableRects } = context;
    if (active === null || collisionRect === null) return undefined;
    const status = dragData(active)?.status;
    let nearest: ClientRect | undefined;
    for (const { id, data } of droppableContainers.getEnabled()) {
      const rect = droppableRects.get(id);
      if (rect === undefined || id === active.id) continue;
      if (dropData(data.current)?.cardStatus !== status) continue;
      const distance = (rect.top - collisionRect.top) * vertical;
      if (distance <= 1) continue;
      if (nearest === undefined || distance < (nearest.top - collisionRect.top) * vertical) {
        nearest = rect;
      }
    }
    return nearest === undefined ? undefined : { x: nearest.left, y: nearest.top };
  }

  const step = directionOf(event.code);
  if (step === 0) return undefined;
  event.preventDefault();
  const { active, collisionRect, droppableContainers, droppableRects } = context;
  if (active === null || collisionRect === null) return undefined;

  const from = centerX(collisionRect);
  let next: ClientRect | undefined;
  for (const { id } of droppableContainers.getEnabled()) {
    const rect = droppableRects.get(id);
    if (rect === undefined || !accepts(active, id)) continue;
    const distance = (centerX(rect) - from) * step;
    // One pixel of tolerance: the column the card is already centered on is not "next".
    if (distance <= 1) continue;
    if (next === undefined || distance < (centerX(next) - from) * step) next = rect;
  }
  if (next === undefined) return undefined;
  return { x: centerX(next) - collisionRect.width / 2, y: next.top };
};

export const screenReaderInstructions: ScreenReaderInstructions = {
  draggable:
    'To move a ticket, press Space or Enter, choose a column with the Left and Right arrow keys ' +
    'or a place in the column with Up and Down, then press Space or Enter to drop it, ' +
    'or Escape to cancel.',
};

const reference = (active: Active): string => dragData(active)?.reference ?? 'The ticket';
const columnLabel = (id: unknown): string =>
  isBoardStatus(id) ? TICKET_STATUS_META[id].label : 'no column';

const targetLabel = (over: { id: unknown; data: { current?: unknown } }): string => {
  const card = dropData(over.data.current);
  return card === undefined ? columnLabel(over.id) : `the place of ${card.reference}`;
};

export const announcements: Announcements = {
  onDragStart: ({ active }) => `Picked up ${reference(active)}.`,
  onDragOver: ({ active, over }) =>
    over === null
      ? `${reference(active)} is not over a column it can move to.`
      : `${reference(active)} is over ${targetLabel(over)}.`,
  onDragEnd: ({ active, over }) =>
    over === null
      ? `${reference(active)} was not moved.`
      : `${reference(active)} was dropped on ${targetLabel(over)}.`,
  onDragCancel: ({ active }) => `Move cancelled. ${reference(active)} was not moved.`,
};
