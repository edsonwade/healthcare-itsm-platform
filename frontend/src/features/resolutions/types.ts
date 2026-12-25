import type { PriorityCode, SlaState, TicketStatus } from '@/components/common';
import type { InvestigationStatus } from '@/features/investigations/types';

/*
 * Resolution DTOs as the backend sends them (TASK-033 ResolutionDtos.java, TASK-035
 * ReopeningDtos.java). Instants are ISO-8601 strings; durations are whole seconds.
 */

/** The SLA result a resolution keeps for its cycle. */
export type SlaOutcome = Extract<
  SlaState,
  'RESOLVED_WITHIN_SLA' | 'RESOLVED_OUTSIDE_SLA' | 'NOT_CONFIGURED'
>;

/** One immutable row; a correction is a new row that supersedes the one it corrects. */
export type Resolution = {
  id: string;
  cycleId: string;
  ticketId: string;
  analystId: string | null;
  supersedesId: string | null;
  supersededById: string | null;
  /** The row in force: not superseded. */
  current: boolean;
  resolvedAt: string;
  resolvedBy: string;
  summary: string;
  rootCause: string | null;
  solution: string | null;
  calendarSeconds: number;
  /** Time the SLA clock consumed; null when no SLA policy applied. */
  businessSeconds: number | null;
  slaOutcome: SlaOutcome;
  createdAt: string;
  createdBy: string;
};

/**
 * A resolution cycle with its rows, oldest first. `durationSeconds` runs from opening to closing,
 * or to `serverTime` while open; `slaOutcome` is the current resolution's.
 */
export type ResolutionCycle = {
  id: string;
  ticketId: string;
  cycleNumber: number;
  openedAt: string;
  closedAt: string | null;
  open: boolean;
  reopenReason: string | null;
  durationSeconds: number;
  slaOutcome: SlaOutcome | null;
  resolutions: Resolution[];
  serverTime: string;
};

/** The newest investigation of a cycle, in short. */
export type InvestigationSummary = {
  id: string;
  title: string;
  status: InvestigationStatus;
  findings: string | null;
  rootCause: string | null;
  startedAt: string;
  completedAt: string | null;
};

/** Final SLA figures of a cycle; target and deadline are null without a policy. */
export type SlaPerformance = {
  state: SlaOutcome;
  targetSeconds: number | null;
  deadlineAt: string | null;
  consumedSeconds: number;
  waitingSeconds: number;
  breachedAt: string | null;
};

/** How the cycle before the latest reopening ended. */
export type PreviousCycle = {
  id: string;
  cycleNumber: number;
  openedAt: string;
  closedAt: string | null;
  /** The resolution in force (newest correction). */
  resolution: Pick<
    Resolution,
    'id' | 'summary' | 'rootCause' | 'solution' | 'resolvedAt' | 'resolvedBy' | 'calendarSeconds'
  > | null;
  /** Null when no SLA clock ran for the cycle. */
  sla: SlaPerformance | null;
};

/**
 * One entry of `GET /tickets/reopened`: a ticket reopened at least once, whatever its status is
 * now. "Previous" is the cycle before the latest reopening, "current" the one it opened.
 */
export type ReopenedTicket = {
  ticketId: string;
  easyVistaReference: string;
  priorityCode: PriorityCode;
  status: TicketStatus;
  originalProblem: { subject: string; description: string | null; errorMessage: string | null };
  reopenCount: number;
  reopenReason: string | null;
  reopenedAt: string;
  currentCycleId: string;
  /** Null when the earlier cycle was never recorded. */
  previousCycle: PreviousCycle | null;
  previousInvestigation: InvestigationSummary | null;
  currentInvestigation: InvestigationSummary | null;
};
