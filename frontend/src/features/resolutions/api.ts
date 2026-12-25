import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import type { StatusTransitionRequest } from '@/features/kanban/types';
import { ticketKeys } from '@/features/tickets/api';
import type { PageResponse, Ticket } from '@/features/tickets/types';
import { http } from '@/lib/api/http';
import { queryKeys } from '@/lib/api/queryKeys';
import type { ReopenedTicket, ResolutionCycle } from './types';

/**
 * Resolution keys sit under the ticket detail and the reopened page under the ticket lists, so
 * everything that already refreshes those (a Kanban move included) refreshes these too.
 */
export const resolutionKeys = {
  cycles: (ticketId: string) => [...ticketKeys.detail(ticketId), 'resolution-cycles'] as const,
  reopened: (page: number) => [...ticketKeys.lists(), 'reopened', { page }] as const,
};

const REOPENED_PAGE_SIZE = 20;

/** Tickets reopened at least once, latest reopening first. `page` is 1-based (the API is 0-based). */
export function useReopenedTickets(page: number) {
  return useQuery({
    queryKey: resolutionKeys.reopened(page),
    queryFn: ({ signal }) =>
      http<PageResponse<ReopenedTicket>>(
        `/tickets/reopened?page=${page - 1}&size=${REOPENED_PAGE_SIZE}`,
        { signal },
      ),
    placeholderData: keepPreviousData,
    refetchOnWindowFocus: true,
  });
}

const ticketPath = (id: string) => `/tickets/${encodeURIComponent(id)}`;

/** The ticket's resolution cycles, oldest first, each with its resolution rows. */
export function useResolutionCycles(ticketId: string) {
  return useQuery({
    queryKey: resolutionKeys.cycles(ticketId),
    queryFn: ({ signal }) =>
      http<ResolutionCycle[]>(`${ticketPath(ticketId)}/resolution-cycles`, { signal }),
    refetchOnWindowFocus: true,
  });
}

export type ResolveTicketRequest = Omit<StatusTransitionRequest, 'target'> & { reason: string };

/**
 * Resolves the ticket: the reason becomes the resolution summary and the server closes the open
 * cycle in the same transaction.
 */
export function useResolveTicket(ticketId: string) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (request: ResolveTicketRequest) =>
      http<Ticket>(`${ticketPath(ticketId)}/status-transitions`, {
        method: 'POST',
        body: { ...request, target: 'RESOLVED' } satisfies StatusTransitionRequest,
      }),
    onSuccess: (ticket) => {
      queryClient.setQueryData(ticketKeys.detail(ticketId), ticket);
    },
    // Also after a failure: a 409 means the ticket on screen is out of date. Not awaited, so the
    // dialog does not wait for the reads.
    onSettled: () => {
      void queryClient.invalidateQueries({ queryKey: ticketKeys.detail(ticketId) });
      void queryClient.invalidateQueries({ queryKey: ticketKeys.lists() });
      void queryClient.invalidateQueries({ queryKey: queryKeys.sla.ticket(ticketId) });
    },
  });
}
