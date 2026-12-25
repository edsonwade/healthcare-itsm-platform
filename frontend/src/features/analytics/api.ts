import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { useAuth } from '@/features/auth/authContext';
import { useUserTimeZone } from '@/features/tickets/api';
import { http } from '@/lib/api/http';
import { isRangeValid, performanceParams, trendParams } from './schemas';
import { todayIn } from './format';
import type { PerformanceFilters, PerformanceResponse, TrendsResponse } from './types';

/** Kept here because `lib/api/queryKeys.ts` is outside TASK-044's allowed paths (as in tickets). */
export const analyticsKeys = {
  all: ['analytics'] as const,
  performance: (query: string) => [...analyticsKeys.all, 'performance', query] as const,
  trends: (query: string) => [...analyticsKeys.all, 'trends', query] as const,
};

/** The owner reads everyone's figures, an analyst their own, a viewer none (the API answers 403). */
export function useCanReadPerformance(): boolean {
  const { state } = useAuth();
  return state.status === 'authenticated' && state.user.role !== 'VIEWER';
}

const withQuery = (path: string, query: string) => (query === '' ? path : `${path}?${query}`);

export function usePerformance(filters: PerformanceFilters) {
  const query = performanceParams(filters).toString();
  return useQuery({
    queryKey: analyticsKeys.performance(query),
    queryFn: ({ signal }) =>
      http<PerformanceResponse>(withQuery('/analytics/performance', query), { signal }),
    enabled: useCanReadPerformance() && isRangeValid(filters),
    // Keep the previous figures on screen while new filters load (no flash to a skeleton).
    placeholderData: keepPreviousData,
  });
}

export function useTrends(filters: PerformanceFilters) {
  const query = trendParams(filters, todayIn(useUserTimeZone())).toString();
  return useQuery({
    queryKey: analyticsKeys.trends(query),
    queryFn: ({ signal }) =>
      http<TrendsResponse>(withQuery('/analytics/trends', query), { signal }),
    enabled: useCanReadPerformance() && isRangeValid(filters),
    placeholderData: keepPreviousData,
  });
}
