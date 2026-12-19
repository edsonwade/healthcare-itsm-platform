import { z } from 'zod';
import type { PriorityCode } from '@/components/common';
import type { DashboardFilters } from './types';

/*
 * Dashboard filters live in the URL search params (react-typescript skill). Values that do not
 * parse are dropped, so a hand-edited URL never reaches the API malformed.
 */

export const PRIORITY_CODES: readonly PriorityCode[] = ['P1', 'P2', 'P3', 'P4', 'P5'];

const isoDate = z.iso.date();
const priority = z.enum(['P1', 'P2', 'P3', 'P4', 'P5']);

function parseDate(value: string | null): string | null {
  return value !== null && isoDate.safeParse(value).success ? value : null;
}

export function parseFilters(params: URLSearchParams): DashboardFilters {
  const wanted = new Set(
    params.getAll('priority').flatMap((value) => {
      const parsed = priority.safeParse(value);
      return parsed.success ? [parsed.data] : [];
    }),
  );
  return {
    from: parseDate(params.get('from')),
    to: parseDate(params.get('to')),
    // Canonical order, no duplicates: the same filters always give the same query key.
    priorities: PRIORITY_CODES.filter((code) => wanted.has(code)),
  };
}

/** Search params for `filters`, in a fixed order (also used as the API query string). */
export function filtersToParams(filters: DashboardFilters): URLSearchParams {
  const params = new URLSearchParams();
  if (filters.from !== null) params.set('from', filters.from);
  if (filters.to !== null) params.set('to', filters.to);
  filters.priorities.forEach((code) => params.append('priority', code));
  return params;
}

/** The backend answers 422 when the start is after the end; the page checks it first. */
export function isRangeValid(filters: DashboardFilters): boolean {
  return filters.from === null || filters.to === null || filters.from <= filters.to;
}

export function hasActiveFilters(filters: DashboardFilters): boolean {
  return filters.from !== null || filters.to !== null || filters.priorities.length > 0;
}
