import type { PriorityCode, SlaState, SlaTimingMode } from '@/components/common';

/*
 * SLA API contract (backend sla.api / sla.application views, TASK-027). Instants are ISO-8601
 * strings; durations are whole seconds.
 */

/** `GET /priorities` (backend `PriorityResponse`). */
export type Priority = {
  id: string;
  code: PriorityCode;
  label: string;
  levelName: string;
  colorToken: string;
  sortOrder: number;
};

/** One policy version (backend `SlaPolicyView`). */
export type SlaPolicy = {
  id: string;
  priorityId: string;
  calendarId: string | null;
  timingMode: SlaTimingMode;
  targetResponseSeconds: number | null;
  targetResolutionSeconds: number;
  waitingPausesClock: boolean;
  warningPct: number;
  criticalPct: number;
  escalationThresholds: number[];
  effectiveFrom: string;
  active: boolean;
  version: number | null;
};

/** `PUT /sla/policies` (backend `PublishSlaPolicyRequest`). */
export type PublishSlaPolicyRequest = {
  priorityCode: PriorityCode;
  calendarId: string | null;
  timingMode: SlaTimingMode;
  targetResponseSeconds: number | null;
  targetResolutionSeconds: number;
  waitingPausesClock: boolean;
  warningPct: number;
  criticalPct: number;
  escalationThresholds: number[];
};

export const DAYS_OF_WEEK = [
  'MONDAY',
  'TUESDAY',
  'WEDNESDAY',
  'THURSDAY',
  'FRIDAY',
  'SATURDAY',
  'SUNDAY',
] as const;
export type DayOfWeek = (typeof DAYS_OF_WEEK)[number];

export type WorkingHours = { day: DayOfWeek; start: string; end: string };
export type Holiday = { date: string; description: string | null; recurringYearly: boolean };

/** A business calendar (backend `SlaCalendarView`). */
export type SlaCalendar = {
  id: string;
  name: string;
  zoneId: string;
  defaultCalendar: boolean;
  workingHours: WorkingHours[];
  holidays: Holiday[];
  version: number | null;
};

/** `POST /sla/calendars`, `PUT /sla/calendars/{id}` (backend `SaveSlaCalendarRequest`). */
export type SaveSlaCalendarRequest = {
  name: string;
  zoneId: string;
  defaultCalendar: boolean;
  workingHours: WorkingHours[];
  holidays: Holiday[];
  version: number | null;
};

/** The SLA of one resolution cycle (backend `SlaTrackingView`). */
export type SlaTracking = {
  id: string;
  cycleId: string;
  ticketId: string;
  policyId: string | null;
  state: SlaState;
  timingMode: SlaTimingMode | null;
  cycleStartedAt: string;
  deadlineAt: string | null;
  responseDeadlineAt: string | null;
  firstResponseAt: string | null;
  investigationStartedAt: string | null;
  resolvedAt: string | null;
  consumedSeconds: number;
  remainingSeconds: number | null;
  consumedPct: number | null;
  paused: boolean;
  waitingSeconds: number;
  breachedAt: string | null;
  evaluatedAt: string | null;
};

/** `GET /tickets/{id}/sla` (backend `TicketSlaView`). */
export type TicketSla = {
  ticketId: string;
  serverTime: string;
  current: SlaTracking | null;
  nextWorkingTransitionAt: string | null;
  clockRunning: boolean;
  previousCycles: SlaTracking[];
};
