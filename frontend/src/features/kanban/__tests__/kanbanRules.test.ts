import { describe, expect, it } from 'vitest';
import type { TicketSummary } from '@/features/tickets/types';
import { BOARD_STATUSES, boardTargets, canMove, needsReason } from '../lifecycle';
import { sortTickets, type SlaSortKey } from '../ordering';
import {
  DEFAULT_KANBAN_FILTERS,
  hasActiveKanbanFilters,
  kanbanFiltersToParams,
  parseKanbanFilters,
  transitionFormSchema,
} from '../schemas';

describe('board lifecycle', () => {
  // APPLICATION_ARCHITECTURE.md §3, without ARCHIVED (not a column).
  it.each([
    ['NEW', ['TO_DO', 'IN_PROGRESS', 'WAITING', 'RESOLVED']],
    ['TO_DO', ['IN_PROGRESS', 'WAITING', 'RESOLVED']],
    ['IN_PROGRESS', ['TO_DO', 'WAITING', 'RESOLVED']],
    ['WAITING', ['TO_DO', 'IN_PROGRESS', 'RESOLVED']],
    ['RESOLVED', ['REOPENED']],
    ['REOPENED', ['IN_PROGRESS', 'WAITING', 'RESOLVED']],
    ['ARCHIVED', []],
  ] as const)('%s can move to %j', (from, targets) => {
    expect(boardTargets(from)).toEqual(targets);
    BOARD_STATUSES.forEach((to) =>
      expect(canMove(from, to)).toBe((targets as readonly string[]).includes(to)),
    );
  });

  it('asks for a reason only for Resolved and Reopened', () => {
    expect(BOARD_STATUSES.filter(needsReason)).toEqual(['RESOLVED', 'REOPENED']);
  });
});

describe('board filters in the URL', () => {
  it('round-trips and leaves defaults out', () => {
    const filters = {
      q: 'vpn',
      priorities: ['P1' as const, 'P3' as const],
      statuses: ['WAITING' as const],
      sort: 'deadline' as const,
    };
    const params = kanbanFiltersToParams(filters);
    expect(params.toString()).toBe('q=vpn&priority=P1&priority=P3&status=WAITING&sort=deadline');
    expect(parseKanbanFilters(params)).toEqual(filters);
    expect(kanbanFiltersToParams(DEFAULT_KANBAN_FILTERS).toString()).toBe('');
  });

  it('drops unknown values, duplicates and ARCHIVED, and keeps one canonical order', () => {
    const parsed = parseKanbanFilters(
      new URLSearchParams(
        `q=${'x'.repeat(150)}&priority=P5&priority=P1&priority=P1&priority=P9&status=ARCHIVED&sort=bogus`,
      ),
    );
    expect(parsed).toEqual({
      q: 'x'.repeat(100),
      priorities: ['P1', 'P5'],
      statuses: [],
      sort: 'urgency',
    });
  });

  it('does not count the order as a filter', () => {
    expect(hasActiveKanbanFilters({ ...DEFAULT_KANBAN_FILTERS, sort: 'received' })).toBe(false);
    expect(hasActiveKanbanFilters({ ...DEFAULT_KANBAN_FILTERS, statuses: ['NEW'] })).toBe(true);
  });
});

describe('transition form', () => {
  it('requires a non-blank reason within the backend limits', () => {
    const valid = (reason: string, note = '') =>
      transitionFormSchema.safeParse({ reason, note }).success;
    expect(valid('   ')).toBe(false);
    expect(valid('x'.repeat(500))).toBe(true);
    expect(valid('x'.repeat(501))).toBe(false);
    expect(valid('ok', 'x'.repeat(2_001))).toBe(false);
  });
});

describe('sortTickets', () => {
  const ticket = (id: string, overrides: Partial<TicketSummary> = {}): TicketSummary => ({
    id,
    easyVistaReference: id,
    subject: id,
    priorityCode: 'P3',
    status: 'NEW',
    categoryId: null,
    subcategoryId: null,
    receivedAt: '2026-12-15T09:00:00Z',
    updatedAt: '2026-12-15T09:00:00Z',
    favorite: false,
    version: 0,
    ...overrides,
  });
  const key = (
    state: SlaSortKey['state'],
    remainingSeconds: number | null = null,
    deadlineAt: string | null = null,
  ): SlaSortKey => ({ state, remainingSeconds, deadlineAt });
  const order = (tickets: TicketSummary[]) => tickets.map(({ id }) => id);

  it('urgency: SLA severity, then remaining time, then priority, then oldest', () => {
    const tickets = [
      ticket('none-old', { receivedAt: '2026-12-01T09:00:00Z' }),
      ticket('none-p1', { priorityCode: 'P1' }),
      ticket('none-new'),
      ticket('within'),
      ticket('approaching'),
      ticket('critical-late'),
      ticket('critical-soon'),
      ticket('breached'),
    ];
    const slas = new Map([
      ['within', key('WITHIN_SLA', 10)],
      ['approaching', key('APPROACHING', 5_000)],
      ['critical-late', key('CRITICAL', 900)],
      ['critical-soon', key('CRITICAL', 60)],
      ['breached', key('BREACHED', -10)],
    ]);
    expect(order(sortTickets(tickets, slas, 'urgency'))).toEqual([
      'breached',
      'critical-soon',
      'critical-late',
      'approaching',
      'within',
      'none-p1',
      'none-old',
      'none-new',
    ]);
  });

  it('deadline: soonest first, tickets without one last', () => {
    const slas = new Map([
      ['b', key('WITHIN_SLA', 1, '2026-12-20T00:00:00Z')],
      ['c', key('BREACHED', -1, '2026-12-10T00:00:00Z')],
    ]);
    expect(order(sortTickets([ticket('a'), ticket('b'), ticket('c')], slas, 'deadline'))).toEqual([
      'c',
      'b',
      'a',
    ]);
  });

  it('received: oldest first, and never reorders its input', () => {
    const input = [ticket('new'), ticket('old', { receivedAt: '2026-01-01T00:00:00Z' })];
    expect(order(sortTickets(input, new Map(), 'received'))).toEqual(['old', 'new']);
    expect(order(input)).toEqual(['new', 'old']);
  });
});
