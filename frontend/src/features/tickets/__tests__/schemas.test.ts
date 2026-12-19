import { describe, expect, it } from 'vitest';
import { formatFileSize, isoToZonedLocal, zonedLocalToIso } from '../format';
import {
  DEFAULT_FILTERS,
  emptyFormValues,
  hasActiveFilters,
  listFiltersToApiParams,
  listFiltersToParams,
  parseListFilters,
  ticketFormSchema,
  toRegisterRequest,
  toUpdateRequest,
} from '../schemas';
import { mapServerError } from '../serverErrors';
import { ApiError } from '@/lib/api/apiError';

const CATEGORY = '00000000-0000-4000-8000-0000000000c1';

describe('ticket list filters in the URL', () => {
  it('parses valid params in canonical order and drops malformed ones', () => {
    const filters = parseListFilters(
      new URLSearchParams(
        'q=%20vpn%20&status=WAITING&status=NEW&status=BOGUS&priority=P3&priority=P1&priority=P9' +
          `&categoryId=${CATEGORY}&includeArchived=true&favorites=true&sort=subject,asc&page=3`,
      ),
    );
    expect(filters).toEqual({
      q: 'vpn',
      statuses: ['NEW', 'WAITING'],
      priorities: ['P1', 'P3'],
      categoryId: CATEGORY,
      includeArchived: true,
      favorites: true,
      sort: 'subject',
      direction: 'asc',
      page: 3,
    });
  });

  it('falls back to the defaults for unknown sort, bad category and bad page', () => {
    const filters = parseListFilters(
      new URLSearchParams('sort=password,asc&categoryId=not-a-uuid&page=-2&favorites=yes'),
    );
    expect(filters).toEqual(DEFAULT_FILTERS);
    expect(hasActiveFilters(filters)).toBe(false);
  });

  it('round-trips through the URL and leaves defaults out', () => {
    expect(listFiltersToParams(DEFAULT_FILTERS).toString()).toBe('');
    const filters = { ...DEFAULT_FILTERS, statuses: ['REOPENED' as const], page: 2 };
    expect(parseListFilters(listFiltersToParams(filters))).toEqual(filters);
  });

  it('sends a 0-based page, the page size and the sort to the API', () => {
    const params = listFiltersToApiParams({ ...DEFAULT_FILTERS, priorities: ['P1'], page: 2 });
    expect(params.toString()).toBe('priority=P1&page=1&size=20&sort=receivedAt%2Cdesc');
  });
});

describe('time zone conversion', () => {
  it('reads and writes datetime-local in the profile time zone', () => {
    expect(isoToZonedLocal('2026-12-15T09:30:00Z', 'Europe/Lisbon')).toBe('2026-12-15T09:30');
    expect(isoToZonedLocal('2026-12-15T09:30:00Z', 'America/New_York')).toBe('2026-12-15T04:30');
    expect(zonedLocalToIso('2026-12-15T04:30', 'America/New_York')).toBe(
      '2026-12-15T09:30:00.000Z',
    );
    // Summer time (UTC+1 in Lisbon).
    expect(zonedLocalToIso('2026-07-01T10:00', 'Europe/Lisbon')).toBe('2026-07-01T09:00:00.000Z');
  });

  it('round-trips across the DST change', () => {
    const iso = '2026-03-29T01:30:00.000Z';
    expect(zonedLocalToIso(isoToZonedLocal(iso, 'Europe/Lisbon'), 'Europe/Lisbon')).toBe(iso);
  });

  it('formats file sizes', () => {
    expect(formatFileSize(512)).toBe('512 B');
    expect(formatFileSize(1536)).toBe('1.5 KB');
    expect(formatFileSize(20 * 1024 * 1024)).toBe('20.0 MB');
  });
});

describe('ticket form', () => {
  const now = new Date('2026-12-15T12:00:00Z');

  it('validates the four quick-register fields', () => {
    const result = ticketFormSchema.safeParse({
      ...emptyFormValues(now, 'Europe/Lisbon'),
      receivedAt: '',
    });
    expect(result.success).toBe(false);
    const fields = result.error?.issues.map((issue) => issue.path.join('.'));
    expect(fields).toEqual(['easyVistaReference', 'subject', 'receivedAt']);
  });

  it('needs a category before a subcategory', () => {
    const result = ticketFormSchema.safeParse({
      ...emptyFormValues(now, 'Europe/Lisbon'),
      easyVistaReference: 'EV-1',
      subject: 'S',
      subcategoryId: CATEGORY,
    });
    expect(result.error?.issues.map((issue) => issue.path.join('.'))).toEqual(['subcategoryId']);
  });

  it('sends only the filled fields when registering, trimmed', () => {
    const values = {
      ...emptyFormValues(now, 'Europe/Lisbon'),
      easyVistaReference: '  EV-1  ',
      subject: ' VPN ',
      requesterName: '   ',
    };
    expect(toRegisterRequest(values, 'Europe/Lisbon')).toEqual({
      easyVistaReference: 'EV-1',
      subject: 'VPN',
      priorityCode: 'P3',
      receivedAt: '2026-12-15T12:00:00.000Z',
    });
  });

  it('always sends tags and the version when updating', () => {
    const values = { ...emptyFormValues(now, 'UTC'), easyVistaReference: 'EV-1', subject: 'S' };
    expect(toUpdateRequest(values, 'UTC', 7)).toMatchObject({ tagIds: [], version: 7 });
  });
});

describe('server errors mapped to fields', () => {
  const fields = [
    'easyVistaReference',
    'subject',
    'tagIds',
    'subcategoryId',
    'categoryId',
  ] as const;

  it('maps 400 field errors, nested names to their root, and ignores unknown fields', () => {
    const error = new ApiError({
      status: 400,
      title: 'Bad Request',
      detail: 'Invalid fields.',
      errors: [
        { field: 'subject', message: 'must not be blank' },
        { field: 'tagIds[0]', message: 'must not be null' },
        { field: 'unknown', message: 'ignored' },
      ],
    });
    expect(mapServerError(error, fields, 'register')).toEqual({
      fieldErrors: { subject: 'must not be blank', tagIds: 'must not be null' },
      formError: 'Some fields need attention.',
      stale: false,
    });
  });

  it('puts a duplicate reference (409) on the reference field when registering', () => {
    const error = new ApiError({ status: 409, title: 'Conflict', detail: 'EV-1 is registered.' });
    expect(mapServerError(error, fields, 'register').fieldErrors).toEqual({
      easyVistaReference: 'EV-1 is registered.',
    });
  });

  it('flags a 409 on update as stale', () => {
    const error = new ApiError({ status: 409, title: 'Conflict', detail: 'Changed since read.' });
    expect(mapServerError(error, fields, 'update')).toEqual({
      fieldErrors: {},
      formError: 'Changed since read.',
      stale: true,
    });
  });

  it('maps 422 classification and tag errors', () => {
    const tag = new ApiError({ status: 422, title: 'Unprocessable', detail: 'Unknown tag.' });
    const sub = new ApiError({
      status: 422,
      title: 'Unprocessable',
      detail: 'Subcategory mismatch.',
    });
    expect(mapServerError(tag, fields, 'register').fieldErrors).toEqual({ tagIds: 'Unknown tag.' });
    expect(mapServerError(sub, fields, 'register').fieldErrors).toEqual({
      subcategoryId: 'Subcategory mismatch.',
    });
  });

  it('gives a generic message for non-API failures', () => {
    expect(mapServerError(new Error('boom'), fields, 'register').formError).toBe(
      'The ticket could not be saved. Try again.',
    );
  });
});
