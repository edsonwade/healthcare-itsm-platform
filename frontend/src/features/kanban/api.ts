import {
  keepPreviousData,
  useMutation,
  useMutationState,
  useQueries,
  useQuery,
  useQueryClient,
  type UseQueryResult,
} from '@tanstack/react-query';
import type { TicketSla } from '@/features/sla/types';
import { ticketKeys } from '@/features/tickets/api';
import type { PageResponse, Ticket, TicketSummary } from '@/features/tickets/types';
import { http } from '@/lib/api/http';
import { queryKeys } from '@/lib/api/queryKeys';
import { slaSortKey, type SlaSortKey } from './ordering';
import type { Board, BoardQuery, BoardStatus, MoveTicket, StatusTransitionRequest } from './types';

/**
 * Board keys sit under the ticket lists, so everything that already refreshes the lists
 * (registering, editing, favorites) refreshes the board too.
 */
export const kanbanKeys = {
  boards: () => [...ticketKeys.lists(), 'board'] as const,
  board: (query: BoardQuery) =>
    [...kanbanKeys.boards(), { q: query.q, priorities: query.priorities }] as const,
  move: ['kanban', 'move'] as const,
};

/** The largest page the API serves. */
const OPEN_PAGE_SIZE = 200;
/** At most 1,000 open tickets; the board says so when there are more. */
export const OPEN_MAX_PAGES = 5;
/** Resolved tickets grow without end: the board shows only the most recently updated. */
export const RESOLVED_LIMIT = 50;

const OPEN_STATUSES: readonly BoardStatus[] = [
  'NEW',
  'TO_DO',
  'IN_PROGRESS',
  'WAITING',
  'REOPENED',
];

function fetchPage(
  query: BoardQuery,
  statuses: readonly BoardStatus[],
  paging: { page: number; size: number; sort: string },
  signal: AbortSignal,
): Promise<PageResponse<TicketSummary>> {
  const params = new URLSearchParams();
  if (query.q !== '') params.set('q', query.q);
  statuses.forEach((status) => params.append('status', status));
  query.priorities.forEach((priority) => params.append('priority', priority));
  params.set('page', String(paging.page));
  params.set('size', String(paging.size));
  params.set('sort', paging.sort);
  return http<PageResponse<TicketSummary>>(`/tickets?${params.toString()}`, { signal });
}

async function fetchBoard(query: BoardQuery, signal: AbortSignal): Promise<Board> {
  const openPage = (page: number) =>
    fetchPage(query, OPEN_STATUSES, { page, size: OPEN_PAGE_SIZE, sort: 'receivedAt,asc' }, signal);
  const [firstOpen, resolved] = await Promise.all([
    openPage(0),
    fetchPage(
      query,
      ['RESOLVED'],
      { page: 0, size: RESOLVED_LIMIT, sort: 'updatedAt,desc' },
      signal,
    ),
  ]);
  const pages = Math.min(firstOpen.totalPages, OPEN_MAX_PAGES);
  const moreOpen = await Promise.all(
    Array.from({ length: Math.max(0, pages - 1) }, (_, index) => openPage(index + 1)),
  );
  // By id: a ticket that changes while the pages load must not appear twice.
  const byId = new Map<string, TicketSummary>();
  [resolved, firstOpen, ...moreOpen].forEach((page) =>
    page.content.forEach((ticket) => byId.set(ticket.id, ticket)),
  );
  return {
    tickets: [...byId.values()],
    hiddenOpen: Math.max(0, firstOpen.totalElements - OPEN_PAGE_SIZE * OPEN_MAX_PAGES),
    hiddenResolved: Math.max(0, resolved.totalElements - resolved.content.length),
  };
}

export function useBoard(query: BoardQuery) {
  return useQuery({
    queryKey: kanbanKeys.board(query),
    queryFn: ({ signal }) => fetchBoard(query, signal),
    // Keep the current board on screen while the next filters load.
    placeholderData: keepPreviousData,
  });
}

/** SLA order of each ticket, filled in as the answers arrive. */
function combineSortKeys(
  results: UseQueryResult<TicketSla>[],
): { ticketId: string; key: SlaSortKey }[] {
  return results.flatMap(({ data }) => {
    const key = slaSortKey(data);
    return data !== undefined && key !== undefined ? [{ ticketId: data.ticketId, key }] : [];
  });
}

/**
 * The SLA of every ticket shown, for ordering: one `GET /tickets/{id}/sla` per ticket (owner
 * decision 2026-12-21; the API has no bulk read). Same cache entries as `useTicketSla`, which
 * each card uses for its countdown and periodic refresh, so nothing is requested twice.
 */
export function useSlaSortKeys(ticketIds: readonly string[]) {
  return useQueries({
    queries: ticketIds.map((id) => ({
      queryKey: queryKeys.sla.ticket(id),
      queryFn: ({ signal }: { signal: AbortSignal }) =>
        http<TicketSla>(`/tickets/${encodeURIComponent(id)}/sla`, { signal }),
    })),
    combine: combineSortKeys,
  });
}

const toSummary = (ticket: Ticket): TicketSummary => ({
  id: ticket.id,
  easyVistaReference: ticket.easyVistaReference,
  subject: ticket.subject,
  priorityCode: ticket.priorityCode,
  status: ticket.status,
  categoryId: ticket.categoryId,
  subcategoryId: ticket.subcategoryId,
  receivedAt: ticket.receivedAt,
  updatedAt: ticket.updatedAt,
  favorite: ticket.favorite,
  version: ticket.version,
  requesterName: ticket.requesterName,
  source: ticket.source ?? null,
});

/**
 * Moves a ticket to another column. The card moves at once and goes back if the server refuses
 * (409: changed by someone else, or not allowed from its real status). Only that card is restored,
 * so a failed move never undoes another one made meanwhile. The board is then read again, once
 * the last running move has finished.
 *
 * `onFailed` is an option of the hook, not of `mutate`: callbacks given to `mutate` run only for
 * its latest call, and a failure must be reported even if another card was moved meanwhile.
 */
export function useMoveTicket(onFailed: (error: Error, move: MoveTicket) => void) {
  const queryClient = useQueryClient();
  const place = (ticket: TicketSummary) =>
    queryClient.setQueriesData<Board>({ queryKey: kanbanKeys.boards() }, (board) =>
      board === undefined
        ? undefined
        : { ...board, tickets: board.tickets.map((t) => (t.id === ticket.id ? ticket : t)) },
    );

  return useMutation({
    mutationKey: kanbanKeys.move,
    mutationFn: ({ ticket, target, reason, note }: MoveTicket) => {
      const body: StatusTransitionRequest = { target, version: ticket.version };
      if (reason !== undefined) body.reason = reason;
      if (note !== undefined) body.note = note;
      return http<Ticket>(`/tickets/${encodeURIComponent(ticket.id)}/status-transitions`, {
        method: 'POST',
        body,
      });
    },
    onMutate: async ({ ticket, target }) => {
      // A read already on its way would put the card back in its old column.
      await queryClient.cancelQueries({ queryKey: kanbanKeys.boards() });
      place({ ...ticket, status: target });
    },
    onSuccess: (updated) => {
      place(toSummary(updated));
      queryClient.setQueryData(ticketKeys.detail(updated.id), updated);
    },
    onError: (error, move) => {
      place(move.ticket);
      onFailed(error, move);
    },
    onSettled: async (_data, _error, { ticket }) => {
      await Promise.all([
        queryClient.invalidateQueries({ queryKey: queryKeys.sla.ticket(ticket.id) }),
        queryClient.invalidateQueries({ queryKey: ticketKeys.detail(ticket.id) }),
        queryClient.isMutating({ mutationKey: kanbanKeys.move }) === 1
          ? queryClient.invalidateQueries({ queryKey: ticketKeys.lists() })
          : undefined,
      ]);
    },
  });
}

/** Tickets with a move still running: their version is stale, so they cannot move again yet. */
export function useMovingTicketIds(): ReadonlySet<string> {
  const ids = useMutationState({
    filters: { mutationKey: kanbanKeys.move, status: 'pending' },
    select: (mutation) => (mutation.state.variables as MoveTicket | undefined)?.ticket.id,
  });
  return new Set(ids.filter((id) => id !== undefined));
}
