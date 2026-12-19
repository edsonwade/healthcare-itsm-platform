import { describe, expect, it } from 'vitest';
import { filtersToParams, hasActiveFilters, isRangeValid, parseFilters } from '../schemas';

describe('dashboard filters in the URL', () => {
  it('reads dates and priorities, in canonical order without duplicates', () => {
    const filters = parseFilters(
      new URLSearchParams('from=2026-11-01&to=2026-11-30&priority=P3&priority=P1&priority=P3'),
    );
    expect(filters).toEqual({ from: '2026-11-01', to: '2026-11-30', priorities: ['P1', 'P3'] });
  });

  it('drops values that do not parse', () => {
    const filters = parseFilters(
      new URLSearchParams('from=2026-13-01&to=yesterday&priority=P9&priority=p1&priority=P2'),
    );
    expect(filters).toEqual({ from: null, to: null, priorities: ['P2'] });
  });

  it('writes the same filters back in a fixed order', () => {
    const params = filtersToParams({ from: '2026-11-01', to: null, priorities: ['P1', 'P2'] });
    expect(params.toString()).toBe('from=2026-11-01&priority=P1&priority=P2');
    expect(filtersToParams({ from: null, to: null, priorities: [] }).toString()).toBe('');
  });

  it('accepts open and ordered ranges and refuses an inverted one', () => {
    expect(isRangeValid({ from: null, to: null, priorities: [] })).toBe(true);
    expect(isRangeValid({ from: '2026-12-01', to: '2026-12-01', priorities: [] })).toBe(true);
    expect(isRangeValid({ from: '2026-12-02', to: '2026-12-01', priorities: [] })).toBe(false);
  });

  it('knows when any filter is active', () => {
    expect(hasActiveFilters({ from: null, to: null, priorities: [] })).toBe(false);
    expect(hasActiveFilters({ from: null, to: null, priorities: ['P5'] })).toBe(true);
    expect(hasActiveFilters({ from: null, to: '2026-12-01', priorities: [] })).toBe(true);
  });
});
