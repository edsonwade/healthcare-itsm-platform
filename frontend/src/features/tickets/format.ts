/*
 * Date and size formatting for the ticket screens (enterprise-ui-ux skill: dates in the user's
 * time zone). A `datetime-local` input holds a wall-clock time without a zone; these helpers
 * read and write it in the user's profile time zone, not the browser's, so what the analyst
 * types is what the backend stores as an instant.
 */

const pad = (value: number): string => String(value).padStart(2, '0');

function safeZone(timeZone: string): string | undefined {
  try {
    new Intl.DateTimeFormat('en', { timeZone }).format(0);
    return timeZone;
  } catch {
    return undefined;
  }
}

/** Wall-clock fields of `epochMs` in `timeZone`, as if they were UTC (for offset arithmetic). */
function wallClockAsUtc(epochMs: number, timeZone: string | undefined): number {
  const parts = new Intl.DateTimeFormat('en-US', {
    ...(timeZone !== undefined ? { timeZone } : {}),
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    second: '2-digit',
    hourCycle: 'h23',
  }).formatToParts(new Date(epochMs));
  const get = (type: Intl.DateTimeFormatPartTypes) =>
    Number(parts.find((part) => part.type === type)?.value ?? '0');
  return Date.UTC(
    get('year'),
    get('month') - 1,
    get('day'),
    get('hour'),
    get('minute'),
    get('second'),
  );
}

/** `2026-12-15T18:00` (wall clock in `timeZone`) for an ISO instant; empty if it does not parse. */
export function isoToZonedLocal(iso: string, timeZone: string): string {
  const epoch = Date.parse(iso);
  if (Number.isNaN(epoch)) return '';
  const wall = new Date(wallClockAsUtc(epoch, safeZone(timeZone)));
  return (
    `${wall.getUTCFullYear()}-${pad(wall.getUTCMonth() + 1)}-${pad(wall.getUTCDate())}` +
    `T${pad(wall.getUTCHours())}:${pad(wall.getUTCMinutes())}`
  );
}

/**
 * ISO instant for a `datetime-local` value read as wall clock in `timeZone`. Across a DST change
 * the offset is checked a second time at the result, so the round trip is stable.
 */
export function zonedLocalToIso(local: string, timeZone: string): string {
  const match = /^(\d{4})-(\d{2})-(\d{2})T(\d{2}):(\d{2})$/.exec(local);
  if (match === null) throw new Error(`Not a datetime-local value: ${local}`);
  const [, y, mo, d, h, mi] = match.map(Number) as [number, number, number, number, number, number];
  const zone = safeZone(timeZone);
  const asUtc = Date.UTC(y, mo - 1, d, h, mi);
  let epoch = asUtc - (wallClockAsUtc(asUtc, zone) - asUtc);
  epoch = asUtc - (wallClockAsUtc(epoch, zone) - epoch);
  return new Date(epoch).toISOString();
}

/** `15 Dec 2026, 18:00` in `timeZone` (falls back to the browser zone if it is unknown). */
export function formatDateTime(iso: string, timeZone: string): string {
  const zone = safeZone(timeZone);
  return new Intl.DateTimeFormat('en-GB', {
    ...(zone !== undefined ? { timeZone: zone } : {}),
    day: 'numeric',
    month: 'short',
    year: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
    hourCycle: 'h23',
  }).format(new Date(iso));
}

/** `512 B`, `1.5 KB`, `20.0 MB` (binary units, as the backend's 20MB limit). */
export function formatFileSize(bytes: number): string {
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
}
