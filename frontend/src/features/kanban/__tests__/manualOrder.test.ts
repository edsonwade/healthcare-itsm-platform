import { afterEach, describe, expect, it } from 'vitest';
import { applyManualOrder, moveId, readManualOrder, storeManualOrder } from '../manualOrder';

const tickets = (...ids: string[]) => ids.map((id) => ({ id }));

describe('manual card order', () => {
  afterEach(() => window.localStorage.clear());

  it('moves a card up and down', () => {
    expect(moveId(['a', 'b', 'c'], 'c', 'a')).toEqual(['c', 'a', 'b']);
    expect(moveId(['a', 'b', 'c'], 'a', 'c')).toEqual(['b', 'c', 'a']);
    expect(moveId(['a', 'b'], 'a', 'missing')).toEqual(['a', 'b']);
  });

  it('shows cards never placed by hand above the placed ones', () => {
    expect(applyManualOrder(tickets('a', 'b', 'new'), ['b', 'a'])).toEqual(
      tickets('new', 'b', 'a'),
    );
  });

  it('remembers the order per sort and ignores broken stored values', () => {
    storeManualOrder('urgency', { NEW: ['b', 'a'] });
    expect(readManualOrder('urgency')).toEqual({ NEW: ['b', 'a'] });
    expect(readManualOrder('received')).toEqual({});

    window.localStorage.setItem('pitscc.kanban.order.urgency', 'not json');
    expect(readManualOrder('urgency')).toEqual({});
  });
});
