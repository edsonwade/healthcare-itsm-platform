import { keepPreviousData, useQuery } from '@tanstack/react-query';
import type { PageResponse } from '@/features/tickets/types';
import { http } from '@/lib/api/http';
import { filtersToApiParams, isRangeValid } from './schemas';
import type { SearchFilters, SearchHit } from './types';

/** Same tuple shape as `lib/api/queryKeys.ts`, which is outside TASK-040's allowed paths. */
export const searchKeys = {
  all: ['search'] as const,
  results: (query: string) => [...searchKeys.all, 'results', query] as const,
};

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
