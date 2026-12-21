import { useQueryClient } from '@tanstack/react-query';
import { useCallback } from 'react';
import { ticketKeys } from '@/features/tickets/api';
import { useServerEvents, type ServerEventsStatus } from '@/hooks/useServerEvents';
import { queryKeys } from '@/lib/api/queryKeys';
import type { ServerEvent } from '@/lib/api/sse';
import { kanbanKeys } from './api';

/** Ticket events the backend publishes on /api/v1/stream (BACKEND_ARCHITECTURE.md §9). */
const TICKET_EVENTS: ReadonlySet<string> = new Set([
  'ticket.created',
  'ticket.updated',
  'ticket.status-changed',
]);

/** The ticket an event is about, or undefined when the data is not the expected JSON. */
export function eventTicketId(event: ServerEvent): string | undefined {
  try {
    const data: unknown = JSON.parse(event.data);
    if (typeof data === 'object' && data !== null && 'ticketId' in data) {
      const { ticketId } = data as { ticketId: unknown };
      return typeof ticketId === 'string' ? ticketId : undefined;
    }
  } catch {
    // Not JSON: ignored.
  }
  return undefined;
}

/**
 * Keeps the board in step with changes made elsewhere (another tab, another device): each ticket
 * event re-reads that ticket's SLA and detail, and the board. While a move of this tab is still
 * running the board is not re-read: the move re-reads it when the last one finishes, and an earlier
 * read would put cards back in their old column.
 */
export function useKanbanLiveUpdates(): ServerEventsStatus {
  const queryClient = useQueryClient();
  const onEvent = useCallback(
    (event: ServerEvent) => {
      if (!TICKET_EVENTS.has(event.type)) return;
      const ticketId = eventTicketId(event);
      if (ticketId !== undefined) {
        void queryClient.invalidateQueries({ queryKey: queryKeys.sla.ticket(ticketId) });
        void queryClient.invalidateQueries({ queryKey: ticketKeys.detail(ticketId) });
      }
      if (queryClient.isMutating({ mutationKey: kanbanKeys.move }) === 0) {
        void queryClient.invalidateQueries({ queryKey: ticketKeys.lists() });
      }
    },
    [queryClient],
  );
  return useServerEvents({ onEvent });
}
