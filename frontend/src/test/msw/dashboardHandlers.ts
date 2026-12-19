import { http as rest, HttpResponse, delay } from 'msw';
import type { DashboardResponse } from '@/features/dashboard/types';

/*
 * `GET /api/v1/dashboard` fixtures for component tests, shaped like the backend DashboardResponse
 * (TASK-017). `dashboardHandler` records every request URL so tests can check the filters sent.
 */

export const dashboardFixture = (): DashboardResponse => ({
  filters: { from: null, to: null, priorities: [], timeZone: 'Europe/Lisbon' },
  tickets: { total: 8, investigating: 1, resolved: 3, reopened: 1, pendingAction: 3 },
  sla: {
    approaching: 2,
    critical: 1,
    breached: 1,
    resolvedWithinSla: 2,
    resolvedOutsideSla: 1,
    compliancePct: 66.7,
  },
  resolution: { count: 4, averageSeconds: 26_550 },
  monthlyActivity: [
    { month: '2026-10', received: 1, resolved: 1 },
    { month: '2026-11', received: 2, resolved: 1 },
    { month: '2026-12', received: 4, resolved: 1 },
  ],
  slaRisks: [
    {
      ticketId: '00000000-0000-4000-8000-0000000000a3',
      easyvistaReference: 'EV-T3',
      subject: 'Printer offline on floor 2',
      priority: 'P1',
      slaState: 'BREACHED',
      deadlineAt: '2026-12-01T00:00:00Z',
    },
    {
      ticketId: '00000000-0000-4000-8000-0000000000a4',
      easyvistaReference: 'EV-T4',
      subject: 'Laptop does not boot',
      priority: 'P3',
      slaState: 'CRITICAL',
      deadlineAt: '2026-12-15T18:00:00Z',
    },
  ],
  commonProblems: [
    { category: 'Hardware', subcategory: null, count: 3 },
    { category: 'Network', subcategory: 'VPN', count: 2 },
  ],
  frequentSolutions: [
    { summary: 'Replaced cable', count: 3 },
    { summary: 'Restarted VPN client', count: 1 },
  ],
  performanceScore: {
    periodStart: '2026-11-01',
    periodEnd: '2026-12-01',
    overallScore: 80.5,
    computedAt: '2026-12-01T02:00:00Z',
  },
  resolutionTrends: [
    {
      periodStart: '2026-10-01',
      overallScore: 70,
      slaCompliancePct: 100,
      averageResolutionSeconds: 86_400,
      resolvedCount: 1,
      reopenedCount: 0,
    },
    {
      periodStart: '2026-11-01',
      overallScore: 80.5,
      slaCompliancePct: 0,
      averageResolutionSeconds: 3_600,
      resolvedCount: 1,
      reopenedCount: 1,
    },
  ],
});

/** A dashboard with no data at all (empty period or new installation). */
export const emptyDashboard = (): DashboardResponse => ({
  ...dashboardFixture(),
  tickets: { total: 0, investigating: 0, resolved: 0, reopened: 0, pendingAction: 0 },
  sla: {
    approaching: 0,
    critical: 0,
    breached: 0,
    resolvedWithinSla: 0,
    resolvedOutsideSla: 0,
    compliancePct: null,
  },
  resolution: { count: 0, averageSeconds: null },
  monthlyActivity: [],
  slaRisks: [],
  commonProblems: [],
  frequentSolutions: [],
  performanceScore: null,
  resolutionTrends: [],
});

/** Answers `body` (default: the fixture) and pushes each request URL into `requests`. */
export function dashboardHandler(
  requests: URL[] = [],
  body: () => DashboardResponse = dashboardFixture,
  options: { delayMs?: number } = {},
) {
  return rest.get('*/api/v1/dashboard', async ({ request }) => {
    requests.push(new URL(request.url));
    if (options.delayMs !== undefined) await delay(options.delayMs);
    return HttpResponse.json(body());
  });
}

/** A ProblemDetail failure of `GET /dashboard`. */
export function dashboardFailure(status: number, detail: string) {
  return rest.get('*/api/v1/dashboard', () =>
    HttpResponse.json(
      { title: 'Forbidden', status, detail },
      { status, headers: { 'Content-Type': 'application/problem+json' } },
    ),
  );
}
