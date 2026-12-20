/*
 * Duration and date formatting shared by every screen (enterprise-ui-ux skill): durations as
 * `2d 03h 15m`, seconds shown only under one hour, dates in the user's time zone.
 */

const pad = (value: number): string => String(value).padStart(2, '0');

/** `2d 03h 15m`, `3h 05m`, `15m`; `0m` under a minute. Negative input is treated as its absolute value. */
export function formatDuration(totalSeconds: number): string {
  const seconds = Math.floor(Math.abs(totalSeconds));
  const days = Math.floor(seconds / 86_400);
  const hours = Math.floor((seconds % 86_400) / 3_600);
  const minutes = Math.floor((seconds % 3_600) / 60);
  if (days > 0) return `${days}d ${pad(hours)}h ${pad(minutes)}m`;
  if (hours > 0) return `${hours}h ${pad(minutes)}m`;
  return `${minutes}m`;
}

/**
 * Countdown text: like {@link formatDuration} from one hour up, `14m 05s` / `45s` below it.
 * The sign is dropped; callers say "left" or "overdue".
 */
export function formatCountdown(totalSeconds: number): string {
  const seconds = Math.floor(Math.abs(totalSeconds));
  if (seconds >= 3_600) return formatDuration(seconds);
  const minutes = Math.floor(seconds / 60);
  const rest = seconds % 60;
  return minutes > 0 ? `${minutes}m ${pad(rest)}s` : `${rest}s`;
}

/** `15 Dec 2026, 18:00` in `timeZone` (falls back to the browser zone if it is unknown). */
export function formatDateTime(iso: string, timeZone?: string): string {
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

/** Splits seconds into whole hours and minutes (for duration inputs); the rest is dropped. */
export function toHoursMinutes(totalSeconds: number): { hours: number; minutes: number } {
  const seconds = Math.max(0, Math.floor(totalSeconds));
  return { hours: Math.floor(seconds / 3_600), minutes: Math.floor((seconds % 3_600) / 60) };
}
