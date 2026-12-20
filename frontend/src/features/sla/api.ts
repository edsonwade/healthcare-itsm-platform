import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useAuth } from '@/features/auth/authContext';
import { http } from '@/lib/api/http';
import { queryKeys } from '@/lib/api/queryKeys';
import type {
  Priority,
  PublishSlaPolicyRequest,
  SaveSlaCalendarRequest,
  SlaCalendar,
  SlaPolicy,
  TicketSla,
} from './types';

const withSignal = (signal: AbortSignal | undefined) => (signal !== undefined ? { signal } : {});

/** Only the owner changes SLA policies and calendars (the backend answers 403 to anyone else). */
export function useCanConfigureSla(): boolean {
  const { state } = useAuth();
  return state.status === 'authenticated' && state.user.role === 'OWNER';
}

/** The fixed priorities P1–P5, most urgent first (maps a policy's priorityId to its code). */
export function usePriorities() {
  return useQuery({
    queryKey: queryKeys.priorities,
    queryFn: ({ signal }) => http<Priority[]>('/priorities', withSignal(signal)),
    staleTime: 30 * 60_000,
  });
}

/** Active policy versions, or every version with `includeInactive` (history). */
export function useSlaPolicies(includeInactive = false) {
  return useQuery({
    queryKey: queryKeys.sla.policies(includeInactive),
    queryFn: ({ signal }) =>
      http<SlaPolicy[]>(
        includeInactive ? '/sla/policies?includeInactive=true' : '/sla/policies',
        withSignal(signal),
      ),
  });
}

/** PUT publishes a new version for the priority and retires the previous one. */
export function usePublishSlaPolicy() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (request: PublishSlaPolicyRequest) =>
      http<SlaPolicy>('/sla/policies', { method: 'PUT', body: request }),
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: queryKeys.sla.policyLists() });
    },
  });
}

/** DELETE retires a version without replacement: new cycles of its priority are NOT_CONFIGURED. */
export function useRetireSlaPolicy() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (id: string) =>
      http<SlaPolicy>(`/sla/policies/${encodeURIComponent(id)}`, { method: 'DELETE' }),
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: queryKeys.sla.policyLists() });
    },
  });
}

export function useSlaCalendars() {
  return useQuery({
    queryKey: queryKeys.sla.calendars(),
    queryFn: ({ signal }) => http<SlaCalendar[]>('/sla/calendars', withSignal(signal)),
  });
}

/** Creates (no id) or saves (id; optimistic `version`, 409 when it changed) a calendar. */
export function useSaveSlaCalendar() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ id, request }: { id: string | null; request: SaveSlaCalendarRequest }) =>
      id === null
        ? http<SlaCalendar>('/sla/calendars', { method: 'POST', body: request })
        : http<SlaCalendar>(`/sla/calendars/${encodeURIComponent(id)}`, {
            method: 'PUT',
            body: request,
          }),
    onSuccess: async () => {
      // Saving one as default clears the flag on the previous default: refresh the whole list.
      await queryClient.invalidateQueries({ queryKey: queryKeys.sla.calendars() });
    },
  });
}

/**
 * The live SLA of a ticket. Refetched on focus and every 5 minutes (SLA_ARCHITECTURE.md §6);
 * server events and working-time transitions refetch it through `refetch`.
 */
export function useTicketSla(ticketId: string) {
  return useQuery({
    queryKey: queryKeys.sla.ticket(ticketId),
    queryFn: ({ signal }) =>
      http<TicketSla>(`/tickets/${encodeURIComponent(ticketId)}/sla`, withSignal(signal)),
    refetchInterval: 5 * 60_000,
    refetchOnWindowFocus: true,
  });
}
