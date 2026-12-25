import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import type { StatusTransitionRequest } from '@/features/kanban/types';
import { ticketKeys } from '@/features/tickets/api';
import type { Ticket } from '@/features/tickets/types';
import { http } from '@/lib/api/http';
import { queryKeys } from '@/lib/api/queryKeys';
import type { ResolutionCycle } from './types';

/**
 * Resolution keys sit under the ticket detail, so everything that already refreshes a ticket (a
 * Kanban move included) refreshes its cycles too.
 */
export const resolutionKeys = {
  cycles: (ticketId: string) => [...ticketKeys.detail(ticketId), 'resolution-cycles'] as const,
};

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
