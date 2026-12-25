import { http as rest, HttpResponse } from 'msw';
import type { PerformanceResponse, TrendPoint, TrendsResponse } from '@/features/analytics/types';

/*
 * `GET /analytics/performance` and `/analytics/trends` fixtures, shaped like the backend
 * PerformanceView and PerformanceTrendView (TASK-042, TASK-043). The handlers record every request
 * URL so tests can check the filters sent.
 */

export const performanceFixture = (): PerformanceResponse => ({
  from: '2026-12-01',
  to: '2026-12-15',
  timeZone: 'Europe/Lisbon',
  resolution: {
    ticketsResolved: 4,
    resolutions: 5,
    averageSeconds: 26_550,
    medianSeconds: 7_200,
    fastestSeconds: 900,
    withinSla: 3,
    outsideSla: 1,
  },
  sla: {
    compliancePct: 75,
    breaches: 2,
    openBreached: 1,
    openApproaching: 6,
    averageConsumptionPct: 82.35,
    byPriority: [
      { priority: 'P1', withinSla: 0, outsideSla: 1, compliancePct: 0 },
      { priority: 'P3', withinSla: 3, outsideSla: 0, compliancePct: 100 },
    ],
  },
  quality: {
    reopenedTickets: 1,
    reopenedPct: 20,
    repeatedIncidents: 2,
    effectivenessPct: 80,
    firstTimeResolutionPct: 60,
  },
  workload: {
    assigned: 7,
    underInvestigation: 3,
    waiting: 2,
    resolvedPerWeek: [
      { start: '2026-11-30', count: 1 },
      { start: '2026-12-07', count: 4 },
      { start: '2026-12-14', count: 0 },
    ],
    resolvedPerMonth: [{ start: '2026-12-01', count: 5 }],
  },
  score: {
    configVersion: 2,
    overall: 68.75,
    breakdown: [
      { component: 'SLA', weight: 0.4, value: 60, contribution: 30 },
      { component: 'RESOLUTION', weight: 0.2, value: 100, contribution: 25 },
      { component: 'QUALITY', weight: 0.07, value: 80, contribution: 7 },
      { component: 'EFFECTIVENESS', weight: 0.13, value: 60, contribution: 6.75 },
      { component: 'WORKLOAD', weight: 0.2, value: null, contribution: null },
    ],
  },
});

export const trendPoint = (overrides: Partial<TrendPoint> = {}): TrendPoint => ({
  from: '2026-09-01',
  to: '2026-09-30',
  configVersion: 1,
  overallScore: 90,
  components: { sla: 100, resolution: 100, quality: 95, effectiveness: 90, workload: null },
  resolutions: 10,
  reopenedTickets: 0,
  breaches: 0,
  slaCompliancePct: 100,
  firstTimeResolutionPct: 90,
  reopenedPct: 0,
  averageSeconds: 7_200,
  medianSeconds: 3_600,
  computedAt: '2026-10-01T02:30:00Z',
  ...overrides,
});

/** Results that get worse: more breaches, slower, more reopened. October has no stored result. */
export const decliningTrends = (): TrendsResponse => ({
  period: 'MONTH',
  from: '2025-12-01',
  to: '2026-11-30',
  timeZone: 'UTC',
  analystId: null,
  directions: {
    overallScore: 'FALLING',
    slaCompliance: 'FALLING',
    slaComponent: 'FALLING',
    resolutionTime: 'RISING',
    reopening: 'RISING',
  },
  points: [
    trendPoint({ from: '2026-08-01', to: '2026-08-31', overallScore: 95 }),
    trendPoint(),
    trendPoint({
      from: '2026-11-01',
      to: '2026-11-30',
      overallScore: 60,
      components: { sla: 40, resolution: 50, quality: 75, effectiveness: 60, workload: 80 },
      breaches: 4,
      slaCompliancePct: 50,
      reopenedPct: 25,
      medianSeconds: 14_400,
    }),
  ],
});

export const emptyTrends = (): TrendsResponse => ({
  ...decliningTrends(),
  directions: {
    overallScore: 'UNKNOWN',
    slaCompliance: 'UNKNOWN',
    slaComponent: 'UNKNOWN',
    resolutionTime: 'UNKNOWN',
    reopening: 'UNKNOWN',
  },
  points: [],
});

export function performanceHandler(
  requests: URL[] = [],
  body: () => PerformanceResponse = performanceFixture,
) {
  return rest.get('*/api/v1/analytics/performance', ({ request }) => {
    requests.push(new URL(request.url));
    return HttpResponse.json(body());
  });
}

export function trendsHandler(requests: URL[] = [], body: () => TrendsResponse = decliningTrends) {
  return rest.get('*/api/v1/analytics/trends', ({ request }) => {
    requests.push(new URL(request.url));
    return HttpResponse.json(body());
  });
}

/** A ProblemDetail failure of `GET /analytics/<path>`. */
export function analyticsFailure(path: 'performance' | 'trends', status: number, detail: string) {
  return rest.get(`*/api/v1/analytics/${path}`, () =>
    HttpResponse.json(
      { title: 'Forbidden', status, detail },
      { status, headers: { 'Content-Type': 'application/problem+json' } },
    ),
  );
}
