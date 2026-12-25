import type { PriorityCode } from '@/components/common';

export type ResolutionStatus = 'RESOLVED' | 'UNRESOLVED';
export type PeriodLength = 'WEEK' | 'MONTH';

/** Filters kept in the URL; dates are `yyyy-MM-dd`, both days included. */
export type PerformanceFilters = {
  from: string | null;
  to: string | null;
  priorities: PriorityCode[];
  categoryId: string | null;
  resolutionStatus: ResolutionStatus | null;
  /** Length of the periods in the trends and in the resolved volume. */
  period: PeriodLength;
};

/** `GET /api/v1/analytics/performance` (backend `PerformanceView`, TASK-042). */
export type PerformanceResponse = {
  from: string;
  to: string;
  timeZone: string;
  resolution: {
    ticketsResolved: number;
    resolutions: number;
    averageSeconds: number | null;
    medianSeconds: number | null;
    fastestSeconds: number | null;
    withinSla: number;
    outsideSla: number;
  };
  sla: {
    compliancePct: number | null;
    breaches: number;
    openBreached: number;
    openApproaching: number;
    averageConsumptionPct: number | null;
    byPriority: PriorityCompliance[];
  };
  quality: {
    reopenedTickets: number;
    reopenedPct: number | null;
    repeatedIncidents: number;
    effectivenessPct: number | null;
    firstTimeResolutionPct: number | null;
  };
  workload: {
    assigned: number;
    underInvestigation: number;
    waiting: number;
    resolvedPerWeek: PeriodCount[];
    resolvedPerMonth: PeriodCount[];
  };
  /** `null` until the owner publishes score weights. */
  score: Score | null;
};

export type PriorityCompliance = {
  priority: PriorityCode;
  withinSla: number;
  outsideSla: number;
  compliancePct: number | null;
};

export type PeriodCount = { start: string; count: number };

export type ScoreComponent = 'SLA' | 'RESOLUTION' | 'QUALITY' | 'EFFECTIVENESS' | 'WORKLOAD';

export type Score = {
  configVersion: number;
  overall: number | null;
  breakdown: ScorePart[];
};

export type ScorePart = {
  component: ScoreComponent;
  /** 0 to 1. */
  weight: number;
  /** 0 to 100; `null` when the period has no data for it. */
  value: number | null;
  /** Points added to the overall score. */
  contribution: number | null;
};

/** Direction of the values themselves: a falling resolution time is an improvement. */
export type Direction = 'RISING' | 'FALLING' | 'STABLE' | 'UNKNOWN';

/** `GET /api/v1/analytics/trends` (backend `PerformanceTrendView`, TASK-043). */
export type TrendsResponse = {
  period: PeriodLength;
  from: string;
  to: string;
  timeZone: string;
  analystId: string | null;
  directions: {
    overallScore: Direction;
    slaCompliance: Direction;
    slaComponent: Direction;
    resolutionTime: Direction;
    reopening: Direction;
  };
  /** Oldest first; a period without a stored result is missing. */
  points: TrendPoint[];
};

export type TrendPoint = {
  from: string;
  to: string;
  configVersion: number;
  overallScore: number;
  components: {
    sla: number | null;
    resolution: number | null;
    quality: number | null;
    effectiveness: number | null;
    workload: number | null;
  };
  resolutions: number;
  reopenedTickets: number;
  breaches: number;
  slaCompliancePct: number | null;
  firstTimeResolutionPct: number | null;
  reopenedPct: number | null;
  averageSeconds: number | null;
  medianSeconds: number | null;
  computedAt: string;
};
