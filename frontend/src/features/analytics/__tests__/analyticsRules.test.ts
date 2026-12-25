import { describe, expect, it } from 'vitest';
import { trendPoint } from '@/test/msw/analyticsHandlers';
import { describeDirection, percent, periodLabel, todayIn, trendSlots } from '../format';
import {
  DEFAULT_FILTERS,
  filtersToParams,
  hasActiveFilters,
  isRangeValid,
  parseFilters,
  performanceParams,
  trendParams,
} from '../schemas';

const CATEGORY = '00000000-0000-4000-8000-0000000000c1';

describe('performance filters', () => {
  it('survive a round trip through the URL', () => {
    const url = `from=2026-11-01&to=2026-11-30&priority=P1&priority=P3&categoryId=${CATEGORY}&resolutionStatus=RESOLVED&period=WEEK`;
    expect(filtersToParams(parseFilters(new URLSearchParams(url))).toString()).toBe(url);
  });

  it('drop values the API would refuse', () => {
    const url = 'from=2026-13-01&to=x&priority=P9&categoryId=1&resolutionStatus=OPEN&period=YEAR';
    expect(parseFilters(new URLSearchParams(url))).toEqual(DEFAULT_FILTERS);
  });

  it('do not send the period length with the figures nor count it as a filter', () => {
    const weekly = { ...DEFAULT_FILTERS, period: 'WEEK' as const };
    expect(performanceParams(weekly).toString()).toBe('');
    expect(hasActiveFilters(weekly)).toBe(false);
    expect(hasActiveFilters({ ...weekly, priorities: ['P1'] })).toBe(true);
  });

  it('end an open trend range today, and leave the default range to the API', () => {
    const range = { from: null, to: null, period: 'MONTH' as const };
    expect(trendParams(range, '2026-12-15').toString()).toBe('period=MONTH');
    expect(trendParams({ ...range, from: '2026-12-01' }, '2026-12-15').toString()).toBe(
      'period=MONTH&from=2026-12-01&to=2026-12-15',
    );
    expect(trendParams({ ...range, to: '2026-06-30' }, '2026-12-15').toString()).toBe(
      'period=MONTH&to=2026-06-30',
    );
  });

  it('accept a single day and refuse an inverted range', () => {
    expect(isRangeValid({ from: '2026-12-01', to: '2026-12-01' })).toBe(true);
    expect(isRangeValid({ from: '2026-12-02', to: '2026-12-01' })).toBe(false);
  });
});

describe('trend formatting', () => {
  it('says whether a direction is good or bad for the figure', () => {
    expect(describeDirection('FALLING', false)).toEqual({
      outlook: 'worse',
      text: 'Falling, a decline',
    });
    expect(describeDirection('FALLING', true).outlook).toBe('better');
    expect(describeDirection('RISING', false).outlook).toBe('better');
    expect(describeDirection('RISING', true)).toEqual({
      outlook: 'worse',
      text: 'Rising, a decline',
    });
    expect(describeDirection('STABLE', false).outlook).toBe('neutral');
    expect(describeDirection('UNKNOWN', true).outlook).toBe('neutral');
  });

  it('keeps the place of months and weeks without a stored result', () => {
    const months = [trendPoint({ from: '2026-11-01' }), trendPoint({ from: '2027-01-01' })];
    expect(trendSlots(months, 'MONTH').map(({ label, point }) => [label, point !== null])).toEqual([
      ['Nov 2026', true],
      ['Dec 2026', false],
      ['Jan 2027', true],
    ]);
    const weeks = [trendPoint({ from: '2026-10-19' }), trendPoint({ from: '2026-11-02' })];
    expect(trendSlots(weeks, 'WEEK').map(({ start }) => start)).toEqual([
      '2026-10-19',
      '2026-10-26',
      '2026-11-02',
    ]);
    expect(trendSlots([], 'MONTH')).toEqual([]);
  });

  it('formats values, periods and the day in the user time zone', () => {
    expect(percent(66.666)).toBe('66.7%');
    expect(percent(null)).toBe('—');
    expect(periodLabel('2026-10-05', 'WEEK')).toBe('5 Oct 2026');
    expect(todayIn('Pacific/Auckland', new Date('2026-12-15T12:00:00Z'))).toBe('2026-12-16');
  });
});
