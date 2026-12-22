/*
 * Investigation DTOs as the backend sends them (TASK-031, InvestigationResponses.java).
 * Instants are ISO-8601 strings; durations are whole seconds measured at `serverTime`.
 */

export type InvestigationStatus = 'OPEN' | 'COMPLETED';
export type SessionEndKind = 'PAUSED' | 'STOPPED';

/** One working interval; `workedSeconds` runs up to the server time while it is running. */
export type InvestigationSession = {
  id: string;
  investigationId: string;
  appUserId: string;
  startedAt: string;
  stoppedAt: string | null;
  endKind: SessionEndKind | null;
  running: boolean;
  workedSeconds: number;
};

/**
 * An investigation (Doc §3.5). `activeSeconds` is the working time (sum of sessions);
 * `elapsedSeconds` runs from the first session to completion, or to `serverTime` while open.
 */
export type Investigation = {
  id: string;
  ticketId: string;
  cycleId: string;
  analystId: string | null;
  title: string;
  status: InvestigationStatus;
  symptoms: string | null;
  notes: string | null;
  findings: string | null;
  rootCause: string | null;
  actionsTaken: string | null;
  startedAt: string | null;
  completedAt: string | null;
  activeSeconds: number;
  elapsedSeconds: number;
  running: boolean;
  sessions: InvestigationSession[];
  serverTime: string;
  createdAt: string;
  createdBy: string;
  updatedAt: string;
  updatedBy: string;
  version: number;
};

/** The Doc §3.5 text fields; only the title is required. */
export type InvestigationFields = {
  title: string;
  symptoms: string | null;
  notes: string | null;
  findings: string | null;
  rootCause: string | null;
  actionsTaken: string | null;
};

export type RecordInvestigationRequest = InvestigationFields;
export type UpdateInvestigationRequest = InvestigationFields & { version: number };

export type SessionAction = 'start' | 'pause' | 'stop';
