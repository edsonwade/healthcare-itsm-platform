import { http as rest, HttpResponse } from 'msw';
import type { Priority, SlaCalendar, SlaPolicy, TicketSla } from '@/features/sla/types';

/*
 * SLA API fixtures for tests (TASK-028). Not installed by default: tests that need them call
 * `server.use(...slaHandlers(...))` and may override single endpoints.
 */

const apiUrl = (path: string) => `*/api/v1${path}`;

export const priorityFixtures: Priority[] = (['P1', 'P2', 'P3', 'P4', 'P5'] as const).map(
  (code, index) => ({
    id: `00000000-0000-4000-8000-0000000000a${index + 1}`,
    code,
    label: code,
    levelName: code,
    colorToken: `--priority-${code.toLowerCase()}`,
    sortOrder: index + 1,
  }),
);

export const priorityId = (code: string): string =>
  priorityFixtures.find((p) => p.code === code)?.id ?? '';

export const calendarFixture: SlaCalendar = {
  id: '00000000-0000-4000-8000-0000000000c1',
  name: 'Lisbon office',
  zoneId: 'Europe/Lisbon',
  defaultCalendar: true,
  workingHours: [
    { day: 'MONDAY', start: '09:00', end: '13:00' },
    { day: 'MONDAY', start: '14:00', end: '18:00' },
  ],
  holidays: [{ date: '2026-12-25', description: 'Christmas', recurringYearly: true }],
  version: 3,
};

export const policyFixture: SlaPolicy = {
  id: '00000000-0000-4000-8000-0000000000d1',
  priorityId: priorityId('P1'),
  calendarId: calendarFixture.id,
  timingMode: 'BUSINESS',
  targetResponseSeconds: 1_800,
  targetResolutionSeconds: 4 * 3_600,
  waitingPausesClock: true,
  warningPct: 75,
  criticalPct: 90,
  escalationThresholds: [100],
  effectiveFrom: '2026-12-01T00:00:00Z',
  active: true,
  version: 0,
};

export const problem = (
  status: number,
  detail: string,
  errors?: { field: string; message: string }[],
) =>
  HttpResponse.json(
    { title: 'Error', status, detail, ...(errors !== undefined ? { errors } : {}) },
    { status, headers: { 'Content-Type': 'application/problem+json' } },
  );

export function slaHandlers(
  options: { policies?: SlaPolicy[]; calendars?: SlaCalendar[]; ticketSla?: TicketSla } = {},
) {
  const policies = options.policies ?? [policyFixture];
  const calendars = options.calendars ?? [calendarFixture];
  return [
    rest.get(apiUrl('/priorities'), () => HttpResponse.json(priorityFixtures)),
    rest.get(apiUrl('/sla/policies'), () => HttpResponse.json(policies)),
    rest.get(apiUrl('/sla/calendars'), () => HttpResponse.json(calendars)),
    ...(options.ticketSla !== undefined
      ? [rest.get(apiUrl('/tickets/:id/sla'), () => HttpResponse.json(options.ticketSla))]
      : []),
  ];
}
