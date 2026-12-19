/*
 * Number, duration and date formatting for the dashboard (enterprise-ui-ux skill: durations as
 * `2d 03h 15m`, dates in the user's time zone).
 */

const pad = (value: number): string => String(value).padStart(2, '0');

/** `2d 03h 15m`, `3h 05m`, `15m`; `0m` under a minute. Negative input is treated as 0. */
export function formatDuration(totalSeconds: number): string {
  const seconds = Math.max(0, Math.floor(totalSeconds));
  const days = Math.floor(seconds / 86_400);
  const hours = Math.floor((seconds % 86_400) / 3_600);
  const minutes = Math.floor((seconds % 3_600) / 60);
  if (days > 0) return `${days}d ${pad(hours)}h ${pad(minutes)}m`;
  if (hours > 0) return `${hours}h ${pad(minutes)}m`;
  return `${minutes}m`;
}

/** `66.7%`; an em dash when there is no value. */
export function formatPercent(value: number | null): string {
  return value === null ? '—' : `${value.toFixed(1)}%`;
}

/** `2026-12` → `Dec 2026`. */
export function formatMonth(month: string): string {
  const [year, monthNumber] = month.split('-').map(Number);
  if (year === undefined || monthNumber === undefined || Number.isNaN(year + monthNumber)) {
    return month;
  }
  return new Intl.DateTimeFormat('en', { month: 'short', year: 'numeric', timeZone: 'UTC' }).format(
    new Date(Date.UTC(year, monthNumber - 1, 1)),
  );
}

/** `15 Dec 2026, 18:00` in `timeZone` (falls back to the browser zone if it is unknown). */
export function formatDateTime(iso: string, timeZone: string): string {
  const options: Intl.DateTimeFormatOptions = {
    day: 'numeric',
    month: 'short',
    year: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
    hourCycle: 'h23',
  };
  try {
    return new Intl.DateTimeFormat('en-GB', { ...options, timeZone }).format(new Date(iso));
  } catch {
    return new Intl.DateTimeFormat('en-GB', options).format(new Date(iso));
  }
}

/** `2026-11-01` → `Nov 2026` (snapshot periods start on the first day of the month). */
export function formatPeriod(periodStart: string): string {
  return formatMonth(periodStart.slice(0, 7));
}
