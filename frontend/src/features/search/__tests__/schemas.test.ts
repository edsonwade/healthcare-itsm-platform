import { describe, expect, it } from 'vitest';
import { CATEGORY_NETWORK, TAG_VIP } from '@/test/msw/ticketHandlers';
import {
  DEFAULT_FILTERS,
  filtersToApiParams,
  filtersToParams,
  isRangeValid,
  parseDay,
  parseFilters,
} from '../schemas';

const parse = (query: string) => parseFilters(new URLSearchParams(query));

describe('search filters in the URL', () => {
  it('survive the round trip in a fixed order', () => {
    const query =
      `q=vpn&source=TICKET&source=ARTICLE&status=RESOLVED&priority=P1&categoryId=${CATEGORY_NETWORK}` +
      `&tagId=${TAG_VIP}&from=2026-12-01&to=2026-12-15&includeArchived=true&sort=occurredAt%2Casc&page=3`;
    expect(filtersToParams(parse(query)).toString()).toBe(query);
    expect(parse('source=ARTICLE&source=TICKET&source=TICKET').sources).toEqual([
      'TICKET',
      'ARTICLE',
    ]);
  });

  it('drop what is not valid', () => {
    expect(
      parse(
        'q=%20&source=EMAIL&status=OPEN&priority=P9&categoryId=1&tagId=x&from=2026-02-30&to=soon' +
          '&includeArchived=yes&sort=id,desc&page=-1',
      ),
    ).toEqual(DEFAULT_FILTERS);
    expect(parse(`q=${'a'.repeat(300)}`).q).toHaveLength(200);
  });

  it('take a year still being typed for no day', () => {
    expect(parseDay('0202-12-15')).toBeNull();
    expect(parseDay('2026-12-15')).toBe('2026-12-15');
  });
});

describe('filtersToApiParams', () => {
  it('sends whole days of the user time zone, across a clock change', () => {
    const params = filtersToApiParams(
      { ...DEFAULT_FILTERS, q: 'vpn', from: '2026-10-25', to: '2026-10-25', page: 2 },
      'Europe/Lisbon',
    );
    expect(params.get('from')).toBe('2026-10-24T23:00:00.000Z');
    expect(params.get('to')).toBe('2026-10-26T00:00:00.000Z');
    expect(params.get('page')).toBe('1');
    expect(params.get('size')).toBe('20');
    expect(params.has('sort')).toBe(false);
  });
});

describe('isRangeValid', () => {
  it('accepts one day and open ranges, not a reversed one', () => {
    const range = (from: string | null, to: string | null) =>
      isRangeValid({ ...DEFAULT_FILTERS, from, to });
    expect(range('2026-12-15', '2026-12-15')).toBe(true);
    expect(range(null, '2026-12-15')).toBe(true);
    expect(range('2026-12-16', '2026-12-15')).toBe(false);
  });
});
