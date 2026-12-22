import { http as rest, HttpResponse } from 'msw';
import type { Investigation, InvestigationSession } from '@/features/investigations/types';
import { TICKET_ID } from './ticketHandlers';

/*
 * Investigation fixtures shaped like the backend responses (TASK-031). Tests add the handlers
 * with `server.use(...investigationHandlers(state))` and inspect or change `state` directly.
 */

const apiUrl = (path: string) => `*/api/v1${path}`;

export const INVESTIGATION_ID = '00000000-0000-4000-8000-0000000001a1';
export const INVESTIGATION_ID_2 = '00000000-0000-4000-8000-0000000001a2';
export const USER_ID = '00000000-0000-4000-8000-0000000001f1';

export const sessionFixture = (
  overrides: Partial<InvestigationSession> = {},
): InvestigationSession => ({
  id: '00000000-0000-4000-8000-0000000001b1',
  investigationId: INVESTIGATION_ID,
  appUserId: USER_ID,
  startedAt: '2026-12-15T10:00:00Z',
  stoppedAt: '2026-12-15T10:20:00Z',
  endKind: 'PAUSED',
  running: false,
  workedSeconds: 1_200,
  ...overrides,
});

export const investigationFixture = (overrides: Partial<Investigation> = {}): Investigation => ({
  id: INVESTIGATION_ID,
  ticketId: TICKET_ID,
  cycleId: '00000000-0000-4000-8000-0000000001c1',
  analystId: '00000000-0000-4000-8000-0000000001d1',
  title: 'Check the VPN gateway logs',
  status: 'OPEN',
  symptoms: 'Tunnel closes every 60 minutes.',
  notes: null,
  findings: 'Rekey timer set to 3600 s.',
  rootCause: null,
  actionsTaken: null,
  startedAt: '2026-12-15T10:00:00Z',
  completedAt: null,
  activeSeconds: 1_200,
  elapsedSeconds: 3_600,
  running: false,
  sessions: [sessionFixture()],
  serverTime: '2026-12-15T11:00:00Z',
  createdAt: '2026-12-15T09:55:00Z',
  createdBy: 'owner',
  updatedAt: '2026-12-15T10:20:00Z',
  updatedBy: 'owner',
  version: 2,
  ...overrides,
});

export type InvestigationState = {
  investigations: Investigation[];
  current: InvestigationSession | null;
  /** Request bodies and session actions received, in order. */
  calls: { method: string; path: string; body?: unknown }[];
};

export const investigationState = (
  investigations: Investigation[] = [investigationFixture()],
  current: InvestigationSession | null = null,
): InvestigationState => ({ investigations, current, calls: [] });

/** A small in-memory backend: list, record, update, complete and session actions. */
export function investigationHandlers(state: InvestigationState) {
  const find = (id: unknown) => state.investigations.find((item) => item.id === id);
  const replace = (next: Investigation) => {
    state.investigations = state.investigations.map((item) => (item.id === next.id ? next : item));
  };
  return [
    rest.get(apiUrl('/tickets/:id/investigations'), () => HttpResponse.json(state.investigations)),
    rest.get(apiUrl('/investigation-sessions/current'), () =>
      state.current === null
        ? new HttpResponse(null, { status: 204 })
        : HttpResponse.json(state.current),
    ),
    rest.post(apiUrl('/tickets/:id/investigations'), async ({ request }) => {
      const body = (await request.json()) as Omit<Investigation, 'id'>;
      state.calls.push({ method: 'POST', path: 'record', body });
      const created = investigationFixture({
        ...body,
        id: INVESTIGATION_ID_2,
        status: 'OPEN',
        startedAt: null,
        activeSeconds: 0,
        elapsedSeconds: 0,
        sessions: [],
        version: 0,
      });
      state.investigations = [...state.investigations, created];
      return HttpResponse.json(created, { status: 201 });
    }),
    rest.put(apiUrl('/investigations/:id'), async ({ params, request }) => {
      const body = (await request.json()) as Partial<Investigation>;
      state.calls.push({ method: 'PUT', path: String(params.id), body });
      const current = find(params.id);
      if (current === undefined) return new HttpResponse(null, { status: 404 });
      const next = { ...current, ...body, version: current.version + 1 };
      replace(next);
      return HttpResponse.json(next);
    }),
    rest.post(apiUrl('/investigations/:id/completion'), async ({ params, request }) => {
      const body = await request.json();
      state.calls.push({ method: 'POST', path: `${String(params.id)}/completion`, body });
      const current = find(params.id);
      if (current === undefined) return new HttpResponse(null, { status: 404 });
      const next: Investigation = {
        ...current,
        status: 'COMPLETED',
        completedAt: '2026-12-15T11:00:00Z',
        running: false,
        sessions: current.sessions.map((session) => ({ ...session, running: false })),
        version: current.version + 1,
      };
      replace(next);
      if (state.current?.investigationId === current.id) state.current = null;
      return HttpResponse.json(next);
    }),
    rest.post(apiUrl('/investigations/:id/sessions/:action'), ({ params }) => {
      const action = String(params.action);
      state.calls.push({ method: 'POST', path: `${String(params.id)}/sessions/${action}` });
      const current = find(params.id);
      if (current === undefined) return new HttpResponse(null, { status: 404 });
      if (action === 'start') {
        const session = sessionFixture({
          id: '00000000-0000-4000-8000-0000000001b9',
          investigationId: current.id,
          startedAt: current.serverTime,
          stoppedAt: null,
          endKind: null,
          running: true,
          workedSeconds: 0,
        });
        state.current = session;
        replace({
          ...current,
          running: true,
          startedAt: current.startedAt ?? current.serverTime,
          sessions: [...current.sessions, session],
        });
        return HttpResponse.json(session);
      }
      const stopped = { ...state.current, running: false, endKind: action.toUpperCase() };
      state.current = null;
      replace({
        ...current,
        running: false,
        sessions: current.sessions.map((session) => ({ ...session, running: false })),
      });
      return HttpResponse.json(stopped);
    }),
  ];
}
