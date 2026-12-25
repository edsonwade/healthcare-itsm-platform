import { z } from 'zod';
import { zonedLocalToIso } from '@/features/tickets/format';
import { PRIORITY_CODES, TICKET_STATUSES } from '@/features/tickets/schemas';
import type { SearchFilters, SearchSort, SearchSource } from './types';

/*
 * The search lives in the URL search params (react-typescript skill), so it can be shared and the
 * back button returns to it. Values that do not parse are dropped: a hand-edited URL never reaches
 * the API malformed.
 */

export const PAGE_SIZE = 20;
export const SEARCH_MAX = 200;

export const SEARCH_SOURCES: readonly SearchSource[] = [
  'TICKET',
  'INVESTIGATION',
  'RESOLUTION',
  'ARTICLE',
];

export const SORTS: readonly { value: SearchSort; label: string }[] = [
  { value: '', label: 'Most relevant' },
  { value: 'occurredAt,desc', label: 'Newest first' },
  { value: 'occurredAt,asc', label: 'Oldest first' },
  { value: 'title,asc', label: 'Title' },
];

export const DEFAULT_FILTERS: SearchFilters = {
  q: '',
  sources: [],
  statuses: [],
  priorities: [],
  categoryId: null,
  tagId: null,
  from: null,
  to: null,
  includeArchived: false,
  sort: '',
  page: 1,
};

const uuid = z.uuid();
const isoDate = z.iso.date();

const uuidOrNull = (value: string | null) =>
  value !== null && uuid.safeParse(value).success ? value : null;

/** Known values only, once each and in a fixed order: the same search gives the same query key. */
const pick = <T extends string>(values: readonly string[], known: readonly T[]): T[] =>
  known.filter((value) => values.includes(value));

/** Null unless a real day of the years 1000 to 2999: a year still being typed starts with zeros. */
export function parseDay(value: string | null): string | null {
  return value !== null && /^[12]/.test(value) && isoDate.safeParse(value).success ? value : null;
}

export function parseFilters(params: URLSearchParams): SearchFilters {
  const page = params.get('page');
  return {
    q: (params.get('q') ?? '').trim().slice(0, SEARCH_MAX),
    sources: pick(params.getAll('source'), SEARCH_SOURCES),
    statuses: pick(params.getAll('status'), TICKET_STATUSES),
    priorities: pick(params.getAll('priority'), PRIORITY_CODES),
    categoryId: uuidOrNull(params.get('categoryId')),
    tagId: uuidOrNull(params.get('tagId')),
    from: parseDay(params.get('from')),
    to: parseDay(params.get('to')),
    includeArchived: params.get('includeArchived') === 'true',
    sort: SORTS.find((sort) => sort.value === params.get('sort'))?.value ?? '',
    page: page !== null && /^\d{1,6}$/.test(page) ? Math.max(1, Number(page)) : 1,
  };
}

/** Search params for the page URL, in a fixed order; defaults are left out. */
export function filtersToParams(filters: SearchFilters): URLSearchParams {
  const params = new URLSearchParams();
  if (filters.q !== '') params.set('q', filters.q);
  filters.sources.forEach((value) => params.append('source', value));
  filters.statuses.forEach((value) => params.append('status', value));
  filters.priorities.forEach((value) => params.append('priority', value));
  if (filters.categoryId !== null) params.set('categoryId', filters.categoryId);
  if (filters.tagId !== null) params.set('tagId', filters.tagId);
  if (filters.from !== null) params.set('from', filters.from);
  if (filters.to !== null) params.set('to', filters.to);
  if (filters.includeArchived) params.set('includeArchived', 'true');
  if (filters.sort !== '') params.set('sort', filters.sort);
  if (filters.page > 1) params.set('page', String(filters.page));
  return params;
}

function nextDay(day: string): string {
  return new Date(Date.parse(`${day}T00:00:00Z`) + 86_400_000).toISOString().slice(0, 10);
}

/** Query string for `GET /search`: 0-based page, and the days as instants (`to` is exclusive). */
export function filtersToApiParams(filters: SearchFilters, timeZone: string): URLSearchParams {
  const params = filtersToParams(filters);
  const midnight = (day: string) => zonedLocalToIso(`${day}T00:00`, timeZone);
  if (filters.from !== null) params.set('from', midnight(filters.from));
  if (filters.to !== null) params.set('to', midnight(nextDay(filters.to)));
  params.set('page', String(filters.page - 1));
  params.set('size', String(PAGE_SIZE));
  return params;
}

export function isRangeValid({ from, to }: SearchFilters): boolean {
  return from === null || to === null || from <= to;
}

/** Whether anything besides the text narrows the search. */
export function hasActiveFilters(filters: SearchFilters): boolean {
  return (
    filters.sources.length > 0 ||
    filters.statuses.length > 0 ||
    filters.priorities.length > 0 ||
    filters.categoryId !== null ||
    filters.tagId !== null ||
    filters.from !== null ||
    filters.to !== null ||
    filters.includeArchived
  );
}

/** The same search and order without filters. */
export function clearFilters(filters: SearchFilters): SearchFilters {
  return { ...DEFAULT_FILTERS, q: filters.q, sort: filters.sort };
}
