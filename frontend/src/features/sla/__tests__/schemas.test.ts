import { describe, expect, it } from 'vitest';
import { ApiError } from '@/lib/api/apiError';
import {
  calendarFormToRequest,
  calendarToForm,
  durationSeconds,
  emptyPolicyForm,
  parseThresholds,
  policyFormSchema,
  policyFormToRequest,
  policyToForm,
} from '../schemas';
import { mapSlaServerError } from '../serverErrors';
import { calendarFixture, policyFixture } from '@/test/msw/slaHandlers';

describe('policy form', () => {
  it('starts empty: no target or threshold is assumed', () => {
    const empty = emptyPolicyForm('P4');
    expect(policyFormSchema.safeParse(empty).success).toBe(false);
    expect(empty).toMatchObject({ resolutionHours: '', warningPct: '', criticalPct: '' });
  });

  it('round-trips a version through the form', () => {
    const form = policyToForm('P1', policyFixture);
    expect(policyFormSchema.safeParse(form).success).toBe(true);
    expect(policyFormToRequest(form)).toEqual({
      priorityCode: 'P1',
      timingMode: 'BUSINESS',
      calendarId: policyFixture.calendarId,
      targetResolutionSeconds: 14_400,
      targetResponseSeconds: 1_800,
      waitingPausesClock: true,
      warningPct: 75,
      criticalPct: 90,
      escalationThresholds: [100],
    });
  });

  it('sends no calendar for CALENDAR mode', () => {
    const form = { ...policyToForm('P1', policyFixture), timingMode: 'CALENDAR' as const };
    expect(policyFormToRequest(form).calendarId).toBeNull();
  });

  it('parses durations and escalation thresholds', () => {
    expect(durationSeconds('', '')).toBeNull();
    expect(durationSeconds('0', '0')).toBeNull();
    expect(durationSeconds('', '45')).toBe(2_700);
    expect(parseThresholds('')).toEqual([]);
    expect(parseThresholds(' 80,100 , 150')).toEqual([80, 100, 150]);
    expect(parseThresholds('100, 80')).toBeNull();
    expect(parseThresholds('0')).toBeNull();
    expect(parseThresholds('1000')).toBeNull();
    expect(parseThresholds('8x')).toBeNull();
    expect(parseThresholds(Array.from({ length: 21 }, (_, i) => i + 1).join(','))).toBeNull();
  });

  it('rejects minutes over 59 and a zero response target', () => {
    const form = {
      ...policyToForm('P1', policyFixture),
      resolutionMinutes: '75',
      responseHours: '0',
      responseMinutes: '0',
    };
    const result = policyFormSchema.safeParse(form);
    expect(result.success).toBe(false);
    const paths = result.error?.issues.map((issue) => issue.path.join('.'));
    expect(paths).toEqual(expect.arrayContaining(['resolutionMinutes', 'responseHours']));
  });
});

describe('calendar form', () => {
  it('round-trips a calendar and keeps the version read', () => {
    const request = calendarFormToRequest(calendarToForm(calendarFixture), calendarFixture.version);
    expect(request).toEqual({
      name: 'Lisbon office',
      zoneId: 'Europe/Lisbon',
      defaultCalendar: true,
      workingHours: calendarFixture.workingHours,
      holidays: calendarFixture.holidays,
      version: 3,
    });
  });

  it('cuts HH:mm:ss from the server to HH:mm and sends an empty description as null', () => {
    const form = calendarToForm({
      ...calendarFixture,
      workingHours: [{ day: 'FRIDAY', start: '09:00:30', end: '17:00' }],
      holidays: [{ date: '2026-01-01', description: null, recurringYearly: false }],
    });
    expect(form.workingHours[0]?.start).toBe('09:00');
    expect(calendarFormToRequest(form, null).holidays[0]?.description).toBeNull();
  });
});

describe('mapSlaServerError', () => {
  const known = ['name', 'zoneId', 'workingHours', 'holidays'];

  it('maps indexed 400 fields to form paths', () => {
    const error = new ApiError({
      status: 400,
      title: 'Bad Request',
      errors: [{ field: 'workingHours[1].end', message: 'must be HH:mm' }],
    });
    expect(mapSlaServerError(error, known)).toEqual({
      fieldErrors: { 'workingHours.1.end': 'must be HH:mm' },
      formError: 'Some fields need attention.',
      stale: false,
    });
  });

  it('treats a 409 that names no field as stale', () => {
    const error = new ApiError({
      status: 409,
      title: 'Conflict',
      detail: 'Changed since it was read',
    });
    expect(mapSlaServerError(error, known, { keywords: [['name', 'name']] }).stale).toBe(true);
  });

  it('explains a 403 and a non-API failure', () => {
    expect(
      mapSlaServerError(new ApiError({ status: 403, title: 'Forbidden' }), known).formError,
    ).toBe('Only the owner can change SLA settings.');
    expect(mapSlaServerError(new Error('boom'), known).formError).toBe(
      'The change could not be saved. Try again.',
    );
  });
});
