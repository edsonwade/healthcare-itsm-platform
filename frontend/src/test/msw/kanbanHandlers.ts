import { http as rest, HttpResponse } from 'msw';
import type { TicketStatus } from '@/components/common';
import type { StatusTransitionRequest } from '@/features/kanban/types';
import type { SlaTracking, TicketSla } from '@/features/sla/types';
import type { Ticket } from '@/features/tickets/types';
import { pageOf, summaryOf, ticketFixture } from './ticketHandlers';

/*
 * A small ticket API with state for the Kanban board tests (TASK-029): the list honours the
 * filters and paging the board sends, and a status transition changes what the next read returns.
 */

const apiUrl = (path: string) => `*/api/v1${path}`;

export const boardTicketId = (n: number): string =>
  `00000000-0000-4000-8000-${String(n).padStart(12, '0')}`;

/** Ticket `EV-<n>` in `status`, received on 15 Dec 2026 unless overridden. */
export const boardTicket = (
  n: number,
  status: TicketStatus,
  overrides: Partial<Ticket> = {},
): Ticket =>
  ticketFixture({
    id: boardTicketId(n),
    easyVistaReference: `EV-${n}`,
    subject: `Subject ${n}`,
    status,
    version: 1,
    ...overrides,
  });

/** `GET /tickets/{id}/sla`: an open, running CALENDAR cycle unless overridden. */
export const ticketSla = (ticketId: string, current: Partial<SlaTracking> | null): TicketSla => ({
  ticketId,
  serverTime: new Date().toISOString(),
  current:
    current === null
      ? null
      : {
          id: ticketId,
          cycleId: ticketId,
          ticketId,
          policyId: ticketId,
          state: 'WITHIN_SLA',
          timingMode: 'CALENDAR',
          cycleStartedAt: '2026-12-15T09:30:00Z',
          deadlineAt: '2026-12-31T09:30:00Z',
          responseDeadlineAt: null,
          firstResponseAt: null,
          investigationStartedAt: null,
          resolvedAt: null,
          consumedSeconds: 0,
          remainingSeconds: 86_400,
          consumedPct: 0,
          paused: false,
          waitingSeconds: 0,
          breachedAt: null,
          evaluatedAt: null,
          ...current,
        },
  nextWorkingTransitionAt: null,
  clockRunning: true,
  previousCycles: [],
});

/** Any ticket has no SLA cycle: enough for tests that only pass through the board. */
export const noSlaHandler = () =>
  rest.get(apiUrl('/tickets/:id/sla'), ({ params }) =>
    HttpResponse.json(ticketSla(String(params.id), null)),
  );

const eventStream = (body: ReadableStream<Uint8Array>) =>
  new HttpResponse(body, { headers: { 'Content-Type': 'text/event-stream' } });

/** `GET /stream` that stays open and sends nothing: the board's live updates connect quietly. */
export const idleStreamHandler = () =>
  rest.get(apiUrl('/stream'), () => eventStream(new ReadableStream<Uint8Array>()));

/** `GET /stream` driven by the test (TASK-030): `send` pushes one event to every open stream. */
export function streamApi() {
  const open = new Set<ReadableStreamDefaultController<Uint8Array>>();
  const encoder = new TextEncoder();
  let nextId = 1;
  const handler = rest.get(apiUrl('/stream'), () => {
    let controller: ReadableStreamDefaultController<Uint8Array> | undefined;
    return eventStream(
      new ReadableStream<Uint8Array>({
        start(c) {
          controller = c;
          open.add(c);
        },
        cancel() {
          if (controller !== undefined) open.delete(controller);
        },
      }),
    );
  });
  const send = (type: string, data: Record<string, unknown>) => {
    const chunk = encoder.encode(
      `id: ${nextId++}\nevent: ${type}\ndata: ${JSON.stringify(data)}\n\n`,
    );
    open.forEach((controller) => controller.enqueue(chunk));
  };
  return {
    handler,
    send,
    get openStreams() {
      return open.size;
    },
  };
}

export type RecordedMove = { ticketId: string; body: StatusTransitionRequest };

export function kanbanApi(
  tickets: Ticket[],
  slas: Readonly<Record<string, Partial<SlaTracking>>> = {},
) {
  const store = new Map(tickets.map((ticket) => [ticket.id, ticket]));
  const listRequests: URL[] = [];
  const slaRequests: string[] = [];
  const moves: RecordedMove[] = [];

  const handlers = [
    rest.get(apiUrl('/tickets'), ({ request }) => {
      const url = new URL(request.url);
      listRequests.push(url);
      const statuses = url.searchParams.getAll('status');
      const priorities = url.searchParams.getAll('priority');
      const q = (url.searchParams.get('q') ?? '').toLowerCase();
      const page = Number(url.searchParams.get('page') ?? '0');
      const size = Number(url.searchParams.get('size') ?? '20');
      const matching = [...store.values()].filter(
        (ticket) =>
          (statuses.length === 0 || statuses.includes(ticket.status)) &&
          (priorities.length === 0 || priorities.includes(ticket.priorityCode)) &&
          `${ticket.easyVistaReference} ${ticket.subject}`.toLowerCase().includes(q),
      );
      return HttpResponse.json(
        pageOf(
          matching.slice(page * size, (page + 1) * size).map(summaryOf),
          page,
          size,
          matching.length,
        ),
      );
    }),
    rest.get(apiUrl('/tickets/:id/sla'), ({ params }) => {
      const id = String(params.id);
      slaRequests.push(id);
      return HttpResponse.json(ticketSla(id, slas[id] ?? null));
    }),
    rest.post(apiUrl('/tickets/:id/status-transitions'), async ({ params, request }) => {
      const ticketId = String(params.id);
      const body = (await request.json()) as StatusTransitionRequest;
      moves.push({ ticketId, body });
      const ticket = store.get(ticketId);
      if (ticket === undefined) return new HttpResponse(null, { status: 404 });
      const moved: Ticket = { ...ticket, status: body.target, version: ticket.version + 1 };
      store.set(ticketId, moved);
      return HttpResponse.json(moved);
    }),
  ];
  return { handlers, store, listRequests, slaRequests, moves };
}
