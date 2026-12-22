import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { http } from '@/lib/api/http';
import type {
  Investigation,
  InvestigationSession,
  RecordInvestigationRequest,
  SessionAction,
  UpdateInvestigationRequest,
} from './types';

/**
 * Investigation query keys. They follow the tuple shape of `lib/api/queryKeys.ts` but live here
 * because that file is outside TASK-032's allowed paths (as the ticket keys in TASK-023).
 */
export const investigationKeys = {
  all: ['investigations'] as const,
  ticket: (ticketId: string) => [...investigationKeys.all, 'ticket', ticketId] as const,
  currentSession: () => [...investigationKeys.all, 'current-session'] as const,
};

const withSignal = (signal: AbortSignal | undefined) => (signal !== undefined ? { signal } : {});
const investigationPath = (id: string) => `/investigations/${encodeURIComponent(id)}`;

/** The ticket's investigations, oldest first, each with its sessions and times. */
export function useTicketInvestigations(ticketId: string) {
  return useQuery({
    queryKey: investigationKeys.ticket(ticketId),
    queryFn: ({ signal }) =>
      http<Investigation[]>(
        `/tickets/${encodeURIComponent(ticketId)}/investigations`,
        withSignal(signal),
      ),
    refetchOnWindowFocus: true,
  });
}

/** The signed-in user's running session on any investigation; `null` when there is none (204). */
export function useCurrentSession() {
  return useQuery({
    queryKey: investigationKeys.currentSession(),
    queryFn: async ({ signal }) =>
      (await http<InvestigationSession | undefined>(
        '/investigation-sessions/current',
        withSignal(signal),
      )) ?? null,
    refetchOnWindowFocus: true,
  });
}

/** Refreshes every investigation view: one action can stop a session shown on another ticket. */
function useInvalidateInvestigations() {
  const queryClient = useQueryClient();
  return () => queryClient.invalidateQueries({ queryKey: investigationKeys.all });
}

export function useRecordInvestigation(ticketId: string) {
  const invalidate = useInvalidateInvestigations();
  return useMutation({
    mutationFn: (request: RecordInvestigationRequest) =>
      http<Investigation>(`/tickets/${encodeURIComponent(ticketId)}/investigations`, {
        method: 'POST',
        body: request,
      }),
    onSuccess: invalidate,
  });
}

export function useUpdateInvestigation(id: string) {
  const invalidate = useInvalidateInvestigations();
  return useMutation({
    mutationFn: (request: UpdateInvestigationRequest) =>
      http<Investigation>(investigationPath(id), { method: 'PUT', body: request }),
    onSuccess: invalidate,
  });
}

/** Completes the investigation; sessions still running on it stop on the server. */
export function useCompleteInvestigation(id: string) {
  const invalidate = useInvalidateInvestigations();
  return useMutation({
    mutationFn: (version: number) =>
      http<Investigation>(`${investigationPath(id)}/completion`, {
        method: 'POST',
        body: { version },
      }),
    onSuccess: invalidate,
  });
}

/** Start (or resume), pause or stop the signed-in user's session on the investigation. */
export function useSessionAction(id: string) {
  const invalidate = useInvalidateInvestigations();
  return useMutation({
    mutationFn: (action: SessionAction) =>
      http<InvestigationSession>(`${investigationPath(id)}/sessions/${action}`, {
        method: 'POST',
      }),
    // A 409 (session already running elsewhere, or none) also means the cached view is stale.
    onSettled: invalidate,
  });
}
