import { z } from 'zod';
import type { PriorityCode, TicketStatus } from '@/components/common';
import { isoToZonedLocal, zonedLocalToIso } from './format';
import type {
  RegisterTicketRequest,
  SortDirection,
  Ticket,
  TicketListFilters,
  TicketSortField,
  UpdateTicketRequest,
} from './types';

/*
 * List filters live in the URL search params (react-typescript skill); values that do not parse
 * are dropped, so a hand-edited URL never reaches the API malformed. The form schema mirrors the
 * backend RegisterTicketRequest / UpdateTicketRequest limits; the server stays authoritative and
 * its 400 field errors are mapped back onto these fields (serverErrors.ts).
 */

export const PRIORITY_CODES: readonly PriorityCode[] = ['P1', 'P2', 'P3', 'P4', 'P5'];

export const TICKET_STATUSES: readonly TicketStatus[] = [
  'NEW',
  'TO_DO',
  'IN_PROGRESS',
  'WAITING',
  'RESOLVED',
  'REOPENED',
  'ARCHIVED',
];

export const SORT_FIELDS: readonly { value: TicketSortField; label: string }[] = [
  { value: 'receivedAt', label: 'Received' },
  { value: 'updatedAt', label: 'Last updated' },
  { value: 'priorityCode', label: 'Priority' },
  { value: 'status', label: 'Status' },
  { value: 'subject', label: 'Subject' },
  { value: 'easyvistaReference', label: 'EasyVista reference' },
];

export const PAGE_SIZE = 20;
export const SEARCH_MAX = 100;
export const TEXT_MAX = 20_000;
export const TAGS_MAX = 20;

export const DEFAULT_FILTERS: TicketListFilters = {
  q: '',
  statuses: [],
  priorities: [],
  categoryId: null,
  includeArchived: false,
  favorites: false,
  sort: 'receivedAt',
  direction: 'desc',
  page: 1,
};

const uuid = z.uuid();
const priority = z.enum(['P1', 'P2', 'P3', 'P4', 'P5']);
const status = z.enum([
  'NEW',
  'TO_DO',
  'IN_PROGRESS',
  'WAITING',
  'RESOLVED',
  'REOPENED',
  'ARCHIVED',
]);
const sortField = z.enum([
  'receivedAt',
  'updatedAt',
  'priorityCode',
  'status',
  'subject',
  'easyvistaReference',
]);

function pickAll<T extends string>(
  values: string[],
  schema: z.ZodType<T>,
  order: readonly T[],
): T[] {
  const wanted = new Set(
    values.flatMap((value) => {
      const parsed = schema.safeParse(value);
      return parsed.success ? [parsed.data] : [];
    }),
  );
  // Canonical order, no duplicates: the same filters always give the same query key.
  return order.filter((value) => wanted.has(value));
}

function parseSort(value: string | null): { sort: TicketSortField; direction: SortDirection } {
  const [field, dir] = (value ?? '').split(',');
  const parsedField = sortField.safeParse(field);
  if (!parsedField.success)
    return { sort: DEFAULT_FILTERS.sort, direction: DEFAULT_FILTERS.direction };
  return { sort: parsedField.data, direction: dir === 'asc' ? 'asc' : 'desc' };
}

function parsePage(value: string | null): number {
  if (value === null || !/^\d{1,6}$/.test(value)) return 1;
  return Math.max(1, Number(value));
}

export function parseListFilters(params: URLSearchParams): TicketListFilters {
  const category = params.get('categoryId');
  return {
    q: (params.get('q') ?? '').trim().slice(0, SEARCH_MAX),
    statuses: pickAll(params.getAll('status'), status, TICKET_STATUSES),
    priorities: pickAll(params.getAll('priority'), priority, PRIORITY_CODES),
    categoryId: category !== null && uuid.safeParse(category).success ? category : null,
    includeArchived: params.get('includeArchived') === 'true',
    favorites: params.get('favorites') === 'true',
    ...parseSort(params.get('sort')),
    page: parsePage(params.get('page')),
  };
}

/** Search params for the page URL, in a fixed order; defaults are left out. */
export function listFiltersToParams(filters: TicketListFilters): URLSearchParams {
  const params = new URLSearchParams();
  if (filters.q !== '') params.set('q', filters.q);
  filters.statuses.forEach((value) => params.append('status', value));
  filters.priorities.forEach((value) => params.append('priority', value));
  if (filters.categoryId !== null) params.set('categoryId', filters.categoryId);
  if (filters.includeArchived) params.set('includeArchived', 'true');
  if (filters.favorites) params.set('favorites', 'true');
  if (filters.sort !== DEFAULT_FILTERS.sort || filters.direction !== DEFAULT_FILTERS.direction) {
    params.set('sort', `${filters.sort},${filters.direction}`);
  }
  if (filters.page > 1) params.set('page', String(filters.page));
  return params;
}

/** Query string for `GET /tickets`: same filters, 0-based page, explicit size and sort. */
export function listFiltersToApiParams(filters: TicketListFilters): URLSearchParams {
  const params = listFiltersToParams({ ...filters, page: 1 });
  params.delete('sort');
  params.set('page', String(filters.page - 1));
  params.set('size', String(PAGE_SIZE));
  params.set('sort', `${filters.sort},${filters.direction}`);
  return params;
}

export function hasActiveFilters(filters: TicketListFilters): boolean {
  return (
    filters.q !== '' ||
    filters.statuses.length > 0 ||
    filters.priorities.length > 0 ||
    filters.categoryId !== null ||
    filters.includeArchived ||
    filters.favorites
  );
}

/* ----- Ticket form ----- */

const optionalText = (max: number, label: string) =>
  z.string().max(max, `${label} must be at most ${max.toLocaleString('en')} characters.`);

export const ticketFormSchema = z
  .object({
    easyVistaReference: z
      .string()
      .trim()
      .min(1, 'Enter the EasyVista reference.')
      .max(50, 'The reference must be at most 50 characters.'),
    subject: z
      .string()
      .trim()
      .min(1, 'Enter a subject.')
      .max(255, 'The subject must be at most 255 characters.'),
    priorityCode: priority,
    receivedAt: z
      .string()
      .regex(/^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}$/, 'Enter the date and time it was received.'),
    description: optionalText(TEXT_MAX, 'The description'),
    errorMessage: optionalText(TEXT_MAX, 'The error message'),
    requesterName: optionalText(150, 'The requester name'),
    categoryId: z.string(),
    subcategoryId: z.string(),
    tagIds: z.array(z.string()).max(TAGS_MAX, `Choose at most ${TAGS_MAX} tags.`),
    affectedApplication: optionalText(255, 'The affected application'),
    pastedText: optionalText(TEXT_MAX, 'The pasted text'),
  })
  .refine((values) => values.subcategoryId === '' || values.categoryId !== '', {
    path: ['subcategoryId'],
    message: 'Choose the category first.',
  });

export type TicketFormValues = z.infer<typeof ticketFormSchema>;

/** Form fields the backend can name in a 400 `errors[]` entry. */
export const TICKET_FORM_FIELDS = [
  'easyVistaReference',
  'subject',
  'priorityCode',
  'receivedAt',
  'description',
  'errorMessage',
  'requesterName',
  'categoryId',
  'subcategoryId',
  'tagIds',
  'affectedApplication',
  'pastedText',
] as const satisfies readonly (keyof TicketFormValues)[];

export function emptyFormValues(now: Date, timeZone: string): TicketFormValues {
  return {
    easyVistaReference: '',
    subject: '',
    priorityCode: 'P3',
    receivedAt: isoToZonedLocal(now.toISOString(), timeZone),
    description: '',
    errorMessage: '',
    requesterName: '',
    categoryId: '',
    subcategoryId: '',
    tagIds: [],
    affectedApplication: '',
    pastedText: '',
  };
}

export function ticketToFormValues(ticket: Ticket, timeZone: string): TicketFormValues {
  return {
    easyVistaReference: ticket.easyVistaReference,
    subject: ticket.subject,
    priorityCode: ticket.priorityCode,
    receivedAt: isoToZonedLocal(ticket.receivedAt, timeZone),
    description: ticket.description ?? '',
    errorMessage: ticket.errorMessage ?? '',
    requesterName: ticket.requesterName ?? '',
    categoryId: ticket.categoryId ?? '',
    subcategoryId: ticket.subcategoryId ?? '',
    tagIds: [...ticket.tagIds],
    affectedApplication: ticket.affectedApplication ?? '',
    pastedText: ticket.pastedText ?? '',
  };
}

const blankToUndefined = (value: string): string | undefined =>
  value.trim() === '' ? undefined : value;

/** `POST /tickets` body; blank optional fields are left out. */
export function toRegisterRequest(
  values: TicketFormValues,
  timeZone: string,
): RegisterTicketRequest {
  const request: RegisterTicketRequest = {
    easyVistaReference: values.easyVistaReference.trim(),
    subject: values.subject.trim(),
    priorityCode: values.priorityCode,
    receivedAt: zonedLocalToIso(values.receivedAt, timeZone),
  };
  const optional = {
    description: blankToUndefined(values.description),
    errorMessage: blankToUndefined(values.errorMessage),
    requesterName: blankToUndefined(values.requesterName.trim()),
    categoryId: blankToUndefined(values.categoryId),
    subcategoryId: blankToUndefined(values.subcategoryId),
    affectedApplication: blankToUndefined(values.affectedApplication),
    pastedText: blankToUndefined(values.pastedText),
  };
  for (const [key, value] of Object.entries(optional) as [
    keyof typeof optional,
    string | undefined,
  ][]) {
    if (value !== undefined) request[key] = value;
  }
  if (values.tagIds.length > 0) request.tagIds = [...values.tagIds];
  return request;
}

/** `PUT /tickets/{id}` body: full replacement, so tags are always sent. */
export function toUpdateRequest(
  values: TicketFormValues,
  timeZone: string,
  version: number,
): UpdateTicketRequest {
  const { tagIds, ...rest } = toRegisterRequest(values, timeZone);
  return { ...rest, tagIds: tagIds ?? [], version };
}
