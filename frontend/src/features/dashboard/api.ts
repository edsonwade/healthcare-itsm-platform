import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { http } from '@/lib/api/http';
import { filtersToParams, isRangeValid } from './schemas';
import type { DashboardFilters, DashboardResponse } from './types';

/**
 * Dashboard query keys. They follow the tuple shape of `lib/api/queryKeys.ts` but live here
 * because that file is outside TASK-018's allowed paths; a later task may move them.
 */
export const dashboardKeys = {
  all: ['dashboard'] as const,
  view: (filters: DashboardFilters) => [...dashboardKeys.all, filters] as const,
};

export function fetchDashboard(
  filters: DashboardFilters,
  signal?: AbortSignal,
): Promise<DashboardResponse> {
  const query = filtersToParams(filters).toString();
  return http<DashboardResponse>(query === '' ? '/dashboard' : `/dashboard?${query}`, {
    ...(signal !== undefined ? { signal } : {}),
  });
}

/** `GET /dashboard` for the filters; not sent while the date range is inverted. */
export function useDashboard(filters: DashboardFilters) {
  return useQuery({
    queryKey: dashboardKeys.view(filters),
    queryFn: ({ signal }) => fetchDashboard(filters, signal),
    enabled: isRangeValid(filters),
    // Keep the previous figures on screen while new filters load (no flash to a skeleton).
    placeholderData: keepPreviousData,
  });
}
