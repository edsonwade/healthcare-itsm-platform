import type { PriorityCode, SlaState } from '@/components/common';

/** Filters kept in the URL (`?from=&to=&priority=`); dates are `yyyy-MM-dd`. */
export type DashboardFilters = {
  from: string | null;
  to: string | null;
  priorities: PriorityCode[];
};

/** `GET /api/v1/dashboard` (backend `DashboardResponse`, TASK-017). */
export type DashboardResponse = {
  filters: { from: string | null; to: string | null; priorities: PriorityCode[]; timeZone: string };
  tickets: {
    total: number;
    investigating: number;
    resolved: number;
    reopened: number;
    pendingAction: number;
  };
  sla: {
    approaching: number;
    critical: number;
    breached: number;
    resolvedWithinSla: number;
    resolvedOutsideSla: number;
    compliancePct: number | null;
  };
  resolution: { count: number; averageSeconds: number | null };
  monthlyActivity: MonthlyActivity[];
  slaRisks: SlaRisk[];
  commonProblems: CommonProblem[];
  frequentSolutions: FrequentSolution[];
  performanceScore: PerformanceScore | null;
  resolutionTrends: TrendPoint[];
};

export type MonthlyActivity = { month: string; received: number; resolved: number };

export type SlaRisk = {
  ticketId: string;
  easyvistaReference: string;
  subject: string;
  priority: PriorityCode;
  slaState: Extract<SlaState, 'APPROACHING' | 'CRITICAL' | 'BREACHED'>;
  deadlineAt: string | null;
};

export type CommonProblem = { category: string; subcategory: string | null; count: number };

export type FrequentSolution = { summary: string; count: number };

export type PerformanceScore = {
  periodStart: string;
  periodEnd: string;
  overallScore: number;
  computedAt: string;
};

export type TrendPoint = {
  periodStart: string;
  overallScore: number;
  slaCompliancePct: number | null;
  averageResolutionSeconds: number | null;
  resolvedCount: number;
  reopenedCount: number;
};
