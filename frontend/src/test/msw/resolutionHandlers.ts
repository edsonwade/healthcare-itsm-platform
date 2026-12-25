import { http as rest, HttpResponse } from 'msw';
import type { Resolution, ResolutionCycle } from '@/features/resolutions/types';
import type { Ticket } from '@/features/tickets/types';
import { problem, ticketFixture, TICKET_ID } from './ticketHandlers';

/*
 * Resolution fixtures shaped like the backend responses (TASK-033). Tests add the handlers with
 * `server.use(...resolutionHandlers(state))` and inspect or change `state` directly.
 */

const apiUrl = (path: string) => `*/api/v1${path}`;

export const CYCLE_ID = '00000000-0000-4000-8000-0000000002c1';
export const CYCLE_ID_2 = '00000000-0000-4000-8000-0000000002c2';
export const RESOLUTION_ID = '00000000-0000-4000-8000-0000000002d1';

export const resolutionFixture = (overrides: Partial<Resolution> = {}): Resolution => ({
  id: RESOLUTION_ID,
  cycleId: CYCLE_ID,
  ticketId: TICKET_ID,
  analystId: null,
  supersedesId: null,
  supersededById: null,
  current: true,
  resolvedAt: '2026-12-15T12:35:00Z',
  resolvedBy: 'owner',
  summary: 'Raised the rekey timer.',
  rootCause: null,
  solution: null,
  calendarSeconds: 11_100,
  businessSeconds: 9_000,
  slaOutcome: 'RESOLVED_WITHIN_SLA',
  createdAt: '2026-12-15T12:35:00Z',
  createdBy: 'owner',
  ...overrides,
});

/** Cycle 1, closed after 3h 05m within SLA. */
export const closedCycleFixture = (overrides: Partial<ResolutionCycle> = {}): ResolutionCycle => ({
  id: CYCLE_ID,
  ticketId: TICKET_ID,
  cycleNumber: 1,
  openedAt: '2026-12-15T09:30:00Z',
  closedAt: '2026-12-15T12:35:00Z',
  open: false,
  reopenReason: null,
  durationSeconds: 11_100,
  slaOutcome: 'RESOLVED_WITHIN_SLA',
  resolutions: [resolutionFixture()],
  serverTime: '2026-12-16T09:00:00Z',
  ...overrides,
});

/** An open cycle, 1h 30m old when the server answered. */
export const openCycleFixture = (overrides: Partial<ResolutionCycle> = {}): ResolutionCycle =>
  closedCycleFixture({
    closedAt: null,
    open: true,
    durationSeconds: 5_400,
    slaOutcome: null,
    resolutions: [],
    ...overrides,
  });

export type ResolutionState = {
  ticket: Ticket;
  cycles: ResolutionCycle[];
  /** Bodies of the status transitions accepted, in order (a stale version answers 409). */
  transitions: unknown[];
};

export const resolutionState = (
  cycles: ResolutionCycle[] = [openCycleFixture()],
  ticket: Ticket = ticketFixture(),
): ResolutionState => ({ ticket, cycles, transitions: [] });

/** A small in-memory backend: the ticket, its cycles, and resolving it closes the open cycle. */
export function resolutionHandlers(state: ResolutionState) {
  return [
    rest.get(apiUrl(`/tickets/${TICKET_ID}`), () => HttpResponse.json(state.ticket)),
    rest.get(apiUrl('/tickets/:id/resolution-cycles'), () => HttpResponse.json(state.cycles)),
    rest.post(apiUrl('/tickets/:id/status-transitions'), async ({ request }) => {
      const body = (await request.json()) as { reason: string; version: number };
      if (body.version !== state.ticket.version) {
        return problem(409, 'The ticket was changed since it was read.');
      }
      state.transitions.push(body);
      state.ticket = {
        ...state.ticket,
        status: 'RESOLVED',
        allowedTargets: ['REOPENED', 'ARCHIVED'],
        version: state.ticket.version + 1,
      };
      state.cycles = state.cycles.map((cycle) =>
        cycle.open
          ? closedCycleFixture({
              id: cycle.id,
              cycleNumber: cycle.cycleNumber,
              reopenReason: cycle.reopenReason,
              resolutions: [resolutionFixture({ cycleId: cycle.id, summary: body.reason })],
            })
          : cycle,
      );
      return HttpResponse.json(state.ticket);
    }),
  ];
}
