import { formatPeriod } from '@/features/dashboard/format';
import { formatDuration } from '@/lib/time';
import type { Direction, PeriodLength, TrendPoint } from './types';

export const NO_VALUE = '—';

/** `66.7%`; an em dash when there is no value. */
export function percent(value: number | null): string {
  return value === null ? NO_VALUE : `${value.toFixed(1)}%`;
}

/** `60.0`; an em dash when there is no value. */
export function points(value: number | null): string {
  return value === null ? NO_VALUE : value.toFixed(1);
}

/** `2d 03h 15m`; an em dash when there is no value. */
export function duration(seconds: number | null): string {
  return seconds === null ? NO_VALUE : formatDuration(seconds);
}

/** `2026-10-05` → `5 Oct 2026`. Calendar days have no time zone, so they are read as UTC. */
export function formatDay(day: string): string {
  return new Intl.DateTimeFormat('en-GB', {
    day: 'numeric',
    month: 'short',
    year: 'numeric',
    timeZone: 'UTC',
  }).format(new Date(`${day}T00:00:00Z`));
}

/** Name of the period that starts on `start`: `Oct 2026`, or the Monday of a week. */
export function periodLabel(start: string, period: PeriodLength): string {
  return period === 'WEEK' ? formatDay(start) : formatPeriod(start);
}

/** Today as `yyyy-MM-dd` in `timeZone`. */
export function todayIn(timeZone: string, now: Date = new Date()): string {
  return new Intl.DateTimeFormat('en-CA', {
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    timeZone,
  }).format(now);
}

function nextStart(start: string, period: PeriodLength): string {
  const day = new Date(`${start}T00:00:00Z`);
  if (period === 'WEEK') day.setUTCDate(day.getUTCDate() + 7);
  else day.setUTCMonth(day.getUTCMonth() + 1);
  return day.toISOString().slice(0, 10);
}

export type TrendSlot = { start: string; label: string; point: TrendPoint | null };

/**
 * One slot for each period from the first stored result to the last. A period without a result keeps
 * its place, so the charts show a gap instead of joining distant periods.
 */
export function trendSlots(trend: readonly TrendPoint[], period: PeriodLength): TrendSlot[] {
  const byStart = new Map(trend.map((point) => [point.from, point]));
  const last = trend.at(-1)?.from;
  const slots: TrendSlot[] = [];
  let start = trend[0]?.from;
  while (start !== undefined && last !== undefined && start <= last) {
    slots.push({ start, label: periodLabel(start, period), point: byStart.get(start) ?? null });
    start = nextStart(start, period);
  }
  return slots;
}

export type Outlook = 'better' | 'worse' | 'neutral';

/** What a direction means and how it reads, e.g. "Falling, a decline". */
export function describeDirection(
  direction: Direction,
  lowerIsBetter: boolean,
): { outlook: Outlook; text: string } {
  if (direction === 'UNKNOWN') {
    return { outlook: 'neutral', text: 'Not enough periods for a direction' };
  }
  if (direction === 'STABLE') return { outlook: 'neutral', text: 'Stable' };
  const better = (direction === 'FALLING') === lowerIsBetter;
  const word = direction === 'RISING' ? 'Rising' : 'Falling';
  return better
    ? { outlook: 'better', text: `${word}, an improvement` }
    : { outlook: 'worse', text: `${word}, a decline` };
}
