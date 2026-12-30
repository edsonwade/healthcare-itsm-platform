import { keepPreviousData, useQuery } from '@tanstack/react-query';
import type { PageResponse } from '@/features/tickets/types';
import { http } from '@/lib/api/http';
import { filtersToApiParams, isRangeValid } from './schemas';
import type { AnalysisChecklist, SearchFilters, SearchHit, SimilarTicket } from './types';

/** Same tuple shape as `lib/api/queryKeys.ts`, which is outside TASK-040's allowed paths. */
export const searchKeys = {
  all: ['search'] as const,
  results: (query: string) => [...searchKeys.all, 'results', query] as const,
  similar: (ticketId: string) => [...searchKeys.all, 'similar', ticketId] as const,
  checklist: (ticketId: string) => [...searchKeys.all, 'checklist', ticketId] as const,
};

/** Resolved tickets like the given one, best first. Read-only: there is no action on them. */
export function useSimilarTickets(ticketId: string) {
  return useQuery({
    queryKey: searchKeys.similar(ticketId),
    queryFn: ({ signal }) => http<SimilarTicket[]>(`/tickets/${ticketId}/similar`, { signal }),
    // Editing the ticket changes what is similar to it.
    staleTime: 0,
  });
}

/** Problem summary and analysis checklist for a ticket (TASK-055). Read-only. */
export function useAnalysisChecklist(ticketId: string) {
  return useQuery({
    queryKey: searchKeys.checklist(ticketId),
    queryFn: ({ signal }) =>
      http<AnalysisChecklist>(`/tickets/${ticketId}/analysis-checklist`, { signal }),
    staleTime: 0,
  });
}

/** One page of matches; does not ask the server without a text or with an impossible date range. */
export function useSearch(filters: SearchFilters, timeZone: string) {
  const query = filtersToApiParams(filters, timeZone).toString();
  return useQuery({
    queryKey: searchKeys.results(query),
    queryFn: ({ signal }) => http<PageResponse<SearchHit>>(`/search?${query}`, { signal }),
    enabled: filters.q !== '' && isRangeValid(filters),
    placeholderData: keepPreviousData,
    // Coming back from a ticket or article that was just edited must show it as it is now.
    staleTime: 0,
  });
}
