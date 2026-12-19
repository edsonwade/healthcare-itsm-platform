import { describe, expect, it } from 'vitest';
import {
  formatDateTime,
  formatDuration,
  formatMonth,
  formatPercent,
  formatPeriod,
} from '../format';

describe('dashboard formatting', () => {
  it('formats durations as days, zero-padded hours and minutes', () => {
    expect(formatDuration(26_550)).toBe('7h 22m');
    expect(formatDuration(2 * 86_400 + 3 * 3_600 + 15 * 60)).toBe('2d 03h 15m');
    expect(formatDuration(86_400)).toBe('1d 00h 00m');
    expect(formatDuration(3_600 + 5 * 60)).toBe('1h 05m');
    expect(formatDuration(15 * 60 + 59)).toBe('15m');
    expect(formatDuration(30)).toBe('0m');
    expect(formatDuration(-10)).toBe('0m');
  });

  it('formats percentages with one decimal and a dash for no value', () => {
    expect(formatPercent(66.7)).toBe('66.7%');
    expect(formatPercent(0)).toBe('0.0%');
    expect(formatPercent(100)).toBe('100.0%');
    expect(formatPercent(null)).toBe('—');
  });

  it('formats months and snapshot periods', () => {
    expect(formatMonth('2026-12')).toBe('Dec 2026');
    expect(formatMonth('2026-01')).toBe('Jan 2026');
    expect(formatMonth('not-a-month')).toBe('not-a-month');
    expect(formatPeriod('2026-11-01')).toBe('Nov 2026');
  });

  it('formats date-times in the given time zone', () => {
    expect(formatDateTime('2026-12-01T00:00:00Z', 'UTC')).toBe('1 Dec 2026, 00:00');
    expect(formatDateTime('2026-12-01T00:00:00Z', 'Pacific/Honolulu')).toBe('30 Nov 2026, 14:00');
    // Unknown zone: falls back to the browser zone instead of throwing.
    expect(() => formatDateTime('2026-12-01T00:00:00Z', 'Not/AZone')).not.toThrow();
  });
});
