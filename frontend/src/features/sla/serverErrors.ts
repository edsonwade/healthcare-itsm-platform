import { isApiError } from '@/lib/api/apiError';

/*
 * Maps a failed SLA save onto its form. The backend answers:
 * - 400 with `errors[]` {field, message} (Bean Validation on the request DTO);
 * - 403 for anyone but the owner; 404 for an unknown calendar;
 * - 409 when a calendar name is taken or the calendar changed since it was read (stale), or when
 *   another policy version was published at the same time;
 * - 422 for domain rules (thresholds, escalations, calendar for BUSINESS, overlapping windows,
 *   duplicate holiday, unknown zone).
 * Request field names are translated to form field paths with `aliases`; a 422 detail is placed
 * on the first field whose keyword it mentions. The detail is always shown as the form message.
 */

export type ServerErrorMapping = {
  /** Request field (root, without indexes) → form field path. Unlisted fields map to themselves. */
  aliases?: Record<string, string>;
  /** Lower-case keyword in a 409/422 detail → form field path. */
  keywords?: ReadonlyArray<readonly [string, string]>;
};

export type MappedServerError = {
  /** Form field path (e.g. `workingHours.0.start`) → message. */
  fieldErrors: Record<string, string>;
  formError: string;
  /** 409 that is not about a field: the data changed since it was read; reload before saving. */
  stale: boolean;
};

/** `workingHours[0].start` → `workingHours.0.start` (react-hook-form paths). */
const toPath = (field: string): string => field.replace(/\[(\d+)\]/g, '.$1');

export function mapSlaServerError(
  error: unknown,
  known: readonly string[],
  mapping: ServerErrorMapping = {},
): MappedServerError {
  if (!isApiError(error)) {
    return {
      fieldErrors: {},
      formError: 'The change could not be saved. Try again.',
      stale: false,
    };
  }
  const fieldErrors: Record<string, string> = {};
  const isKnown = (path: string) =>
    known.some((field) => path === field || path.startsWith(`${field}.`));
  const put = (path: string, message: string) => {
    if (isKnown(path) && fieldErrors[path] === undefined) fieldErrors[path] = message;
  };

  error.errors.forEach(({ field, message }) => {
    const path = toPath(field);
    const root = path.split('.', 1)[0] ?? path;
    put(mapping.aliases?.[root] ?? path, message);
  });

  const detail = error.detail ?? error.title;
  let placed = false;
  if (error.status === 409 || error.status === 422) {
    const lower = detail.toLowerCase();
    const match = mapping.keywords?.find(([keyword]) => lower.includes(keyword));
    if (match !== undefined) {
      put(match[1], detail);
      placed = true;
    }
  }

  const stale = error.status === 409 && !placed;
  const formError =
    error.status === 403
      ? 'Only the owner can change SLA settings.'
      : error.status === 400 && Object.keys(fieldErrors).length > 0
        ? 'Some fields need attention.'
        : detail;
  return { fieldErrors, formError, stale };
}
