import { z } from 'zod';
import { PRIORITY_CODES } from '@/features/tickets/schemas';
import type { PerformanceFilters } from './types';

/*
 * Performance filters live in the URL search params (react-typescript skill). Values that do not
 * parse are dropped, so a hand-edited URL never reaches the API malformed.
 */

const isoDate = z.iso.date();
const uuid = z.uuid();
const resolutionStatus = z.enum(['RESOLVED', 'UNRESOLVED']);

export const DEFAULT_FILTERS: PerformanceFilters = {
  from: null,
  to: null,
  priorities: [],
  categoryId: null,
  resolutionStatus: null,
  period: 'MONTH',
};

function parsed<T>(schema: z.ZodType<T>, value: string | null): T | null {
  const result = schema.safeParse(value);
  return result.success ? result.data : null;
}

export function parseFilters(params: URLSearchParams): PerformanceFilters {
  const wanted = new Set(params.getAll('priority'));
  return {
    from: parsed(isoDate, params.get('from')),
    to: parsed(isoDate, params.get('to')),
    // Canonical order, no duplicates: the same filters always give the same query key.
    priorities: PRIORITY_CODES.filter((code) => wanted.has(code)),
    categoryId: parsed(uuid, params.get('categoryId')),
    resolutionStatus: parsed(resolutionStatus, params.get('resolutionStatus')),
    period: params.get('period') === 'WEEK' ? 'WEEK' : 'MONTH',
  };
}

/** Query string of `GET /analytics/performance`, which has no period length. */
export function performanceParams(filters: PerformanceFilters): URLSearchParams {
  const params = new URLSearchParams();
  if (filters.from !== null) params.set('from', filters.from);
  if (filters.to !== null) params.set('to', filters.to);
  filters.priorities.forEach((code) => params.append('priority', code));
  if (filters.categoryId !== null) params.set('categoryId', filters.categoryId);
  if (filters.resolutionStatus !== null) params.set('resolutionStatus', filters.resolutionStatus);
  return params;
}

/** Search params of the page; the default period length is left out. */
export function filtersToParams(filters: PerformanceFilters): URLSearchParams {
  const params = performanceParams(filters);
  if (filters.period !== DEFAULT_FILTERS.period) params.set('period', filters.period);
  return params;
}

export type TrendRange = Pick<PerformanceFilters, 'from' | 'to' | 'period'>;

/**
 * Query string of `GET /analytics/trends`. Without an end the API stops at the last closed period,
 * which may be before the chosen start, so an open range ends `today` as the figures do.
 */
export function trendParams({ from, to, period }: TrendRange, today: string): URLSearchParams {
  const params = new URLSearchParams({ period });
  if (from !== null) params.set('from', from);
  const end = to ?? (from !== null ? today : null);
  if (end !== null) params.set('to', end);
  return params;
}

/** The backend answers 422 when the start is after the end; the page checks it first. */
export function isRangeValid(filters: Pick<PerformanceFilters, 'from' | 'to'>): boolean {
  return filters.from === null || filters.to === null || filters.from <= filters.to;
}

/** Whether anything is filtered out; the period length only changes how figures are grouped. */
export function hasActiveFilters(filters: PerformanceFilters): boolean {
  return performanceParams(filters).size > 0;
}
