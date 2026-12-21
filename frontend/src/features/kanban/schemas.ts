import { z } from 'zod';
import { PRIORITY_CODES, SEARCH_MAX } from '@/features/tickets/schemas';
import { BOARD_STATUSES } from './lifecycle';
import type { KanbanFilters, KanbanSort } from './types';

/*
 * Board filters live in the URL search params (react-typescript skill). Values that do not parse
 * are dropped, so a hand-edited URL never reaches the API malformed.
 */

export const KANBAN_SORTS: readonly { value: KanbanSort; label: string }[] = [
  { value: 'urgency', label: 'Urgency' },
  { value: 'deadline', label: 'SLA deadline' },
  { value: 'received', label: 'Oldest received' },
];

export const DEFAULT_KANBAN_FILTERS: KanbanFilters = {
  q: '',
  priorities: [],
  statuses: [],
  sort: 'urgency',
};

/** Known values only, once each, in canonical order (so equal filters share one query key). */
const pick = <T extends string>(values: string[], known: readonly T[]): T[] =>
  known.filter((value) => values.includes(value));

export function parseKanbanFilters(params: URLSearchParams): KanbanFilters {
  const sort = KANBAN_SORTS.find((option) => option.value === params.get('sort'));
  return {
    q: (params.get('q') ?? '').trim().slice(0, SEARCH_MAX),
    priorities: pick(params.getAll('priority'), PRIORITY_CODES),
    statuses: pick(params.getAll('status'), BOARD_STATUSES),
    sort: sort?.value ?? DEFAULT_KANBAN_FILTERS.sort,
  };
}

/** Search params for the page URL, in a fixed order; defaults are left out. */
export function kanbanFiltersToParams(filters: KanbanFilters): URLSearchParams {
  const params = new URLSearchParams();
  if (filters.q !== '') params.set('q', filters.q);
  filters.priorities.forEach((value) => params.append('priority', value));
  filters.statuses.forEach((value) => params.append('status', value));
  if (filters.sort !== DEFAULT_KANBAN_FILTERS.sort) params.set('sort', filters.sort);
  return params;
}

export function hasActiveKanbanFilters(filters: KanbanFilters): boolean {
  return filters.q !== '' || filters.priorities.length > 0 || filters.statuses.length > 0;
}

/** Limits of the backend `StatusTransitionRequest`. */
export const REASON_MAX = 500;
export const NOTE_MAX = 2_000;

export const transitionFormSchema = z.object({
  reason: z
    .string()
    .trim()
    .min(1, 'This field is required.')
    .max(REASON_MAX, `Use at most ${REASON_MAX} characters.`),
  note: z.string().trim().max(NOTE_MAX, `Use at most ${NOTE_MAX} characters.`),
});

export type TransitionFormValues = z.infer<typeof transitionFormSchema>;
