import type { SlaState } from '@/components/common';

/*
 * Resolution DTOs as the backend sends them (TASK-033, ResolutionDtos.java). Instants are ISO-8601
 * strings; durations are whole seconds.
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
