import { z } from 'zod';
import type { PriorityCode } from '@/components/common';
import { toHoursMinutes } from '@/lib/time';
import {
  DAYS_OF_WEEK,
  type PublishSlaPolicyRequest,
  type SaveSlaCalendarRequest,
  type SlaCalendar,
  type SlaPolicy,
} from './types';

/*
 * Form schemas for the SLA settings. They mirror the backend rules (PublishSlaPolicyRequest,
 * SaveSlaCalendarRequest and the domain checks answered with 422) so most mistakes are caught
 * before sending; the server stays the authority and its errors are mapped back to the fields.
 * Nothing is defaulted: every target and threshold is typed by the owner (SLA_ARCHITECTURE.md §2).
 */

export const PRIORITY_CODES = [
  'P1',
  'P2',
  'P3',
  'P4',
  'P5',
] as const satisfies readonly PriorityCode[];

const WHOLE = /^\d+$/;
const blank = (value: string) => value.trim() === '';
const whole = (value: string) => Number.parseInt(value.trim(), 10);

// ------------------------------------------------------------------ policy

export const policyFormSchema = z
  .object({
    priorityCode: z.enum(PRIORITY_CODES),
    timingMode: z.enum(['CALENDAR', 'BUSINESS']),
    calendarId: z.string(),
    resolutionHours: z.string(),
    resolutionMinutes: z.string(),
    responseHours: z.string(),
    responseMinutes: z.string(),
    waitingPausesClock: z.boolean(),
    warningPct: z.string(),
    criticalPct: z.string(),
    escalationThresholds: z.string(),
  })
  .superRefine((values, ctx) => {
    const issue = (path: string, message: string) =>
      ctx.addIssue({ code: 'custom', path: [path], message });

    const duration = (hoursField: string, minutesField: string, hours: string, minutes: string) => {
      let ok = true;
      if (!blank(hours) && !WHOLE.test(hours.trim())) {
        issue(hoursField, 'Enter whole hours.');
        ok = false;
      }
      if (!blank(minutes) && (!WHOLE.test(minutes.trim()) || whole(minutes) > 59)) {
        issue(minutesField, 'Enter minutes from 0 to 59.');
        ok = false;
      }
      return ok;
    };

    if (
      duration(
        'resolutionHours',
        'resolutionMinutes',
        values.resolutionHours,
        values.resolutionMinutes,
      ) &&
      durationSeconds(values.resolutionHours, values.resolutionMinutes) === null
    ) {
      issue('resolutionHours', 'Enter the resolution target.');
    }
    if (
      duration('responseHours', 'responseMinutes', values.responseHours, values.responseMinutes) &&
      !(blank(values.responseHours) && blank(values.responseMinutes)) &&
      durationSeconds(values.responseHours, values.responseMinutes) === null
    ) {
      issue('responseHours', 'The response target must be longer than zero, or left empty.');
    }

    const warning = percent(values.warningPct, 1, 99);
    const critical = percent(values.criticalPct, 2, 100);
    if (warning === null) issue('warningPct', 'Enter a whole percentage from 1 to 99.');
    if (critical === null) issue('criticalPct', 'Enter a whole percentage from 2 to 100.');
    if (warning !== null && critical !== null && warning >= critical) {
      issue('criticalPct', 'The critical threshold must be above the warning threshold.');
    }

    if (parseThresholds(values.escalationThresholds) === null) {
      issue(
        'escalationThresholds',
        'Use up to 20 ascending whole percentages from 1 to 999, separated by commas.',
      );
    }

    if (values.timingMode === 'BUSINESS' && blank(values.calendarId)) {
      issue('calendarId', 'Business hours need a business calendar.');
    }
  });

export type PolicyFormValues = z.infer<typeof policyFormSchema>;

/** Seconds of an hours + minutes pair; null when both are empty or the total is zero. */
export function durationSeconds(hours: string, minutes: string): number | null {
  const h = blank(hours) ? 0 : whole(hours);
  const m = blank(minutes) ? 0 : whole(minutes);
  if (Number.isNaN(h) || Number.isNaN(m)) return null;
  const total = h * 3_600 + m * 60;
  return total > 0 ? total : null;
}

function percent(value: string, min: number, max: number): number | null {
  if (!WHOLE.test(value.trim())) return null;
  const parsed = whole(value);
  return parsed >= min && parsed <= max ? parsed : null;
}

/** `"80, 100, 150"` → `[80, 100, 150]`; empty → `[]`; null when not ascending whole 1–999 (max 20). */
export function parseThresholds(value: string): number[] | null {
  if (blank(value)) return [];
  const parts = value.split(',').map((part) => part.trim());
  if (parts.length > 20 || parts.some((part) => !WHOLE.test(part))) return null;
  const numbers = parts.map((part) => Number.parseInt(part, 10));
  const valid = numbers.every(
    (n, i) => n >= 1 && n <= 999 && (i === 0 || n > (numbers[i - 1] ?? Number.NaN)),
  );
  return valid ? numbers : null;
}

const durationFields = (seconds: number | null) => {
  if (seconds === null) return { hours: '', minutes: '' };
  const { hours, minutes } = toHoursMinutes(seconds);
  return { hours: String(hours), minutes: String(minutes) };
};

/** Empty form for a priority with no policy: nothing is pre-filled except the priority. */
export function emptyPolicyForm(priorityCode: PriorityCode): PolicyFormValues {
  return {
    priorityCode,
    timingMode: 'CALENDAR',
    calendarId: '',
    resolutionHours: '',
    resolutionMinutes: '',
    responseHours: '',
    responseMinutes: '',
    waitingPausesClock: false,
    warningPct: '',
    criticalPct: '',
    escalationThresholds: '',
  };
}

/** The current version as form values, to publish a new version from it. */
export function policyToForm(priorityCode: PriorityCode, policy: SlaPolicy): PolicyFormValues {
  const resolution = durationFields(policy.targetResolutionSeconds);
  const response = durationFields(policy.targetResponseSeconds);
  return {
    priorityCode,
    timingMode: policy.timingMode,
    calendarId: policy.calendarId ?? '',
    resolutionHours: resolution.hours,
    resolutionMinutes: resolution.minutes,
    responseHours: response.hours,
    responseMinutes: response.minutes,
    waitingPausesClock: policy.waitingPausesClock,
    warningPct: String(policy.warningPct),
    criticalPct: String(policy.criticalPct),
    escalationThresholds: policy.escalationThresholds.join(', '),
  };
}

/** Validated form values → request. CALENDAR policies send no calendar. */
export function policyFormToRequest(values: PolicyFormValues): PublishSlaPolicyRequest {
  return {
    priorityCode: values.priorityCode,
    timingMode: values.timingMode,
    calendarId: values.timingMode === 'BUSINESS' ? values.calendarId : null,
    targetResolutionSeconds: durationSeconds(values.resolutionHours, values.resolutionMinutes) ?? 0,
    targetResponseSeconds: durationSeconds(values.responseHours, values.responseMinutes),
    waitingPausesClock: values.waitingPausesClock,
    warningPct: whole(values.warningPct),
    criticalPct: whole(values.criticalPct),
    escalationThresholds: parseThresholds(values.escalationThresholds) ?? [],
  };
}

// ---------------------------------------------------------------- calendar

const TIME = /^(([01]\d|2[0-3]):[0-5]\d|24:00)$/;
const DATE = /^\d{4}-\d{2}-\d{2}$/;

/** Minutes since midnight of `HH:mm` (`24:00` = 1440). */
export function minutesOf(time: string): number {
  const [h, m] = time.split(':').map((part) => Number.parseInt(part, 10));
  return (h ?? 0) * 60 + (m ?? 0);
}

/** Whether the browser knows the IANA zone (the server checks it too). */
export function isKnownZone(zoneId: string): boolean {
  try {
    new Intl.DateTimeFormat('en', { timeZone: zoneId });
    return true;
  } catch {
    return false;
  }
}

export const calendarFormSchema = z
  .object({
    name: z.string().trim().min(1, 'Enter a name.').max(100, 'Use at most 100 characters.'),
    zoneId: z
      .string()
      .trim()
      .min(1, 'Enter an IANA time zone, e.g. Europe/Lisbon.')
      .max(64, 'Use at most 64 characters.'),
    defaultCalendar: z.boolean(),
    workingHours: z
      .array(z.object({ day: z.enum(DAYS_OF_WEEK), start: z.string(), end: z.string() }))
      .max(70, 'Use at most 70 working windows.'),
    holidays: z
      .array(
        z.object({
          date: z.string(),
          description: z.string().max(200, 'Use at most 200 characters.'),
          recurringYearly: z.boolean(),
        }),
      )
      .max(400, 'Use at most 400 holidays.'),
  })
  .superRefine((values, ctx) => {
    if (values.zoneId.trim() !== '' && !isKnownZone(values.zoneId.trim())) {
      ctx.addIssue({ code: 'custom', path: ['zoneId'], message: 'Unknown time zone.' });
    }
    values.workingHours.forEach((window, index) => {
      const startOk = TIME.test(window.start) && window.start !== '24:00';
      const endOk = TIME.test(window.end);
      if (!startOk) {
        ctx.addIssue({
          code: 'custom',
          path: ['workingHours', index, 'start'],
          message: 'Use HH:mm.',
        });
      }
      if (!endOk) {
        ctx.addIssue({
          code: 'custom',
          path: ['workingHours', index, 'end'],
          message: 'Use HH:mm (24:00 for end of day).',
        });
      }
      if (startOk && endOk && minutesOf(window.end) <= minutesOf(window.start)) {
        ctx.addIssue({
          code: 'custom',
          path: ['workingHours', index, 'end'],
          message: 'The end must be after the start.',
        });
      }
    });
    // Overlapping windows on the same day (only well-formed ones are compared).
    values.workingHours.forEach((window, index) => {
      if (!TIME.test(window.start) || !TIME.test(window.end)) return;
      const overlaps = values.workingHours.some(
        (other, otherIndex) =>
          otherIndex < index &&
          other.day === window.day &&
          TIME.test(other.start) &&
          TIME.test(other.end) &&
          minutesOf(window.start) < minutesOf(other.end) &&
          minutesOf(other.start) < minutesOf(window.end),
      );
      if (overlaps) {
        ctx.addIssue({
          code: 'custom',
          path: ['workingHours', index, 'start'],
          message: 'Overlaps another window on the same day.',
        });
      }
    });
    const seen = new Set<string>();
    values.holidays.forEach((holiday, index) => {
      if (!DATE.test(holiday.date)) {
        ctx.addIssue({
          code: 'custom',
          path: ['holidays', index, 'date'],
          message: 'Enter a date.',
        });
        return;
      }
      if (seen.has(holiday.date)) {
        ctx.addIssue({
          code: 'custom',
          path: ['holidays', index, 'date'],
          message: 'This date is already listed.',
        });
      }
      seen.add(holiday.date);
    });
  });

export type CalendarFormValues = z.infer<typeof calendarFormSchema>;

export function emptyCalendarForm(): CalendarFormValues {
  return { name: '', zoneId: '', defaultCalendar: false, workingHours: [], holidays: [] };
}

export function calendarToForm(calendar: SlaCalendar): CalendarFormValues {
  return {
    name: calendar.name,
    zoneId: calendar.zoneId,
    defaultCalendar: calendar.defaultCalendar,
    workingHours: calendar.workingHours.map((w) => ({
      day: w.day,
      start: w.start.slice(0, 5),
      end: w.end.slice(0, 5),
    })),
    holidays: calendar.holidays.map((h) => ({
      date: h.date,
      description: h.description ?? '',
      recurringYearly: h.recurringYearly,
    })),
  };
}

export function calendarFormToRequest(
  values: CalendarFormValues,
  version: number | null,
): SaveSlaCalendarRequest {
  return {
    name: values.name.trim(),
    zoneId: values.zoneId.trim(),
    defaultCalendar: values.defaultCalendar,
    workingHours: values.workingHours,
    holidays: values.holidays.map((h) => ({
      date: h.date,
      description: h.description.trim() === '' ? null : h.description.trim(),
      recurringYearly: h.recurringYearly,
    })),
    version,
  };
}
