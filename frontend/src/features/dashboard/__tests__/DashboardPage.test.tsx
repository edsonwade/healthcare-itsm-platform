import { fireEvent, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeAll, beforeEach, describe, expect, it, vi } from 'vitest';
import { clearAccessToken } from '@/lib/auth/tokenStore';
import { axeViolations, THEMES } from '@/test/a11y';
import {
  dashboardFailure,
  dashboardFixture,
  dashboardHandler,
  emptyDashboard,
} from '@/test/msw/dashboardHandlers';
import { server } from '@/test/msw/server';
import { currentUrl, renderApp } from '@/test/renderApp';

/** Value shown for the KPI whose label is `label` (cards are dt/dd pairs). */
function kpi(label: string): string {
  const term = screen.getByText(label, { selector: 'dt' });
  const value = term.parentElement?.querySelector('dd');
  return value?.textContent ?? '';
}

describe('DashboardPage', () => {
  beforeAll(async () => {
    // The route is lazy: load the page (and Recharts) once up front so the first test does not
    // spend its findBy timeout on the cold module transform.
    await import('../pages/DashboardPage');
    await import('../components/charts');
  });

  beforeEach(() => {
    // jsdom has no ResizeObserver (Recharts ResponsiveContainer); only Date is faked, so MSW,
    // React Query and user-event keep their real timers.
    vi.stubGlobal(
      'ResizeObserver',
      class {
        observe() {}
        unobserve() {}
        disconnect() {}
      },
    );
    vi.useFakeTimers({ toFake: ['Date'] });
    vi.setSystemTime(new Date('2026-12-15T12:00:00Z'));
  });

  afterEach(() => {
    vi.useRealTimers();
    vi.unstubAllGlobals();
    clearAccessToken();
    delete document.documentElement.dataset.theme;
  });

  it('shows every dashboard figure from GET /dashboard', async () => {
    server.use(dashboardHandler());
    renderApp('/dashboard');

    expect(await screen.findByRole('heading', { level: 1, name: 'Dashboard' })).toBeInTheDocument();
    await screen.findByText('Total tickets', { selector: 'dt' });

    expect(kpi('Total tickets')).toBe('8');
    expect(kpi('Investigating')).toBe('1');
    expect(kpi('Resolved')).toBe('3');
    expect(kpi('Reopened')).toBe('1');
    expect(kpi('Pending action')).toBe('3');
    expect(kpi('Approaching SLA')).toBe('2');
    expect(screen.getByText('1 critical')).toBeInTheDocument();
    expect(kpi('Breached SLA')).toBe('1');
    expect(kpi('Average resolution time')).toBe('7h 22m');
    expect(screen.getByText('4 resolutions')).toBeInTheDocument();
    expect(kpi('SLA compliance')).toBe('66.7%');
    expect(screen.getByText('2 within, 1 outside')).toBeInTheDocument();
    expect(kpi('Performance score')).toBe('80.5');

    // SLA risk list: link to the ticket, priority and SLA state as text, overdue time, deadline
    // in the user's zone (Europe/Lisbon).
    const risk = within(screen.getByRole('region', { name: 'SLA risk' }));
    expect(risk.getByRole('link', { name: 'EV-T3' })).toHaveAttribute(
      'href',
      '/tickets/00000000-0000-4000-8000-0000000000a3',
    );
    expect(risk.getByText('Printer offline on floor 2')).toBeInTheDocument();
    expect(risk.getAllByText('Critical').length).toBeGreaterThan(0);
    expect(risk.getByText('Breached')).toBeInTheDocument();
    expect(risk.getByText('· 14d 12h 00m overdue')).toBeInTheDocument();
    expect(risk.getByText('1 Dec 2026, 00:00')).toBeInTheDocument();

    // Charts: visible text summary and an accessible data table.
    const activity = await screen.findByRole('figure', { name: 'Monthly activity' });
    expect(
      within(activity).getByText(
        '7 received and 3 resolved over 3 months; busiest month Dec 2026 with 4 received.',
      ),
    ).toBeInTheDocument();
    const activityTable = within(activity).getByRole('table', { name: 'Monthly activity' });
    expect(within(activityTable).getByRole('rowheader', { name: 'Dec 2026' })).toBeInTheDocument();
    expect(within(activityTable).getAllByRole('row')).toHaveLength(4);

    const trend = await screen.findByRole('figure', { name: 'Resolution performance trend' });
    expect(
      within(trend).getByText('Performance score 70.0 in Oct 2026, 80.5 in Nov 2026.'),
    ).toBeInTheDocument();

    const problems = within(screen.getByRole('region', { name: 'Most common problems' }));
    expect(problems.getAllByRole('listitem').map((item) => item.textContent)).toEqual([
      'Hardware3',
      'Network / VPN2',
    ]);
    const solutions = within(screen.getByRole('region', { name: 'Most frequent solutions' }));
    expect(solutions.getAllByRole('listitem').map((item) => item.textContent)).toEqual([
      'Replaced cable3',
      'Restarted VPN client1',
    ]);
  });

  it('reads the filters from the URL and sends them to the API', async () => {
    const requests: URL[] = [];
    server.use(dashboardHandler(requests));
    renderApp('/dashboard?from=2026-11-01&to=2026-11-30&priority=P1&priority=P9');

    await screen.findByText('Total tickets', { selector: 'dt' });
    expect(requests.at(-1)?.search).toBe('?from=2026-11-01&to=2026-11-30&priority=P1');
    expect(screen.getByLabelText('From')).toHaveValue('2026-11-01');
    expect(screen.getByLabelText('To')).toHaveValue('2026-11-30');
    expect(screen.getByRole('checkbox', { name: 'P1 Critical' })).toBeChecked();
    expect(screen.getByRole('checkbox', { name: 'P2 High' })).not.toBeChecked();
  });

  it('writes filter changes to the URL and refetches with them', async () => {
    const user = userEvent.setup();
    const requests: URL[] = [];
    server.use(dashboardHandler(requests));
    const { router } = renderApp('/dashboard');
    await screen.findByText('Total tickets', { selector: 'dt' });
    expect(requests.at(-1)?.search).toBe('');

    await user.click(screen.getByRole('checkbox', { name: 'P2 High' }));
    await waitFor(() => expect(currentUrl(router)).toBe('/dashboard?priority=P2'));
    await waitFor(() => expect(requests.at(-1)?.search).toBe('?priority=P2'));

    fireEvent.change(screen.getByLabelText('From'), { target: { value: '2026-12-01' } });
    await waitFor(() => expect(currentUrl(router)).toBe('/dashboard?from=2026-12-01&priority=P2'));
    await waitFor(() => expect(requests.at(-1)?.search).toBe('?from=2026-12-01&priority=P2'));

    await user.click(screen.getByRole('button', { name: 'Clear filters' }));
    await waitFor(() => expect(currentUrl(router)).toBe('/dashboard'));
    expect(screen.queryByRole('button', { name: 'Clear filters' })).not.toBeInTheDocument();
  });

  it('reports an inverted date range and sends no request', async () => {
    const requests: URL[] = [];
    server.use(dashboardHandler(requests));
    renderApp('/dashboard?from=2026-12-02&to=2026-12-01');

    expect(
      await screen.findByText('The start date must be on or before the end date.'),
    ).toBeInTheDocument();
    expect(screen.getByLabelText('To')).toHaveAttribute('aria-invalid', 'true');
    expect(screen.queryByText('Total tickets')).not.toBeInTheDocument();
    expect(requests).toHaveLength(0);
  });

  it('shows a skeleton while loading', async () => {
    server.use(dashboardHandler([], dashboardFixture, { delayMs: 150 }));
    renderApp('/dashboard');

    expect(await screen.findByText('Loading dashboard…')).toBeInTheDocument();
    expect(await screen.findByText('Total tickets', { selector: 'dt' })).toBeInTheDocument();
    expect(screen.queryByText('Loading dashboard…')).not.toBeInTheDocument();
  });

  it('offers the next action when there is no data', async () => {
    const user = userEvent.setup();
    server.use(dashboardHandler([], emptyDashboard));
    const { router } = renderApp('/dashboard');

    expect(await screen.findByText('No tickets yet')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Register a ticket' })).toHaveAttribute(
      'href',
      '/tickets/new',
    );

    await user.click(screen.getByRole('checkbox', { name: 'P5 Very low' }));
    expect(await screen.findByText('Nothing matches these filters')).toBeInTheDocument();
    const empty = screen.getByText('Nothing matches these filters').parentElement;
    await user.click(within(empty as HTMLElement).getByRole('button', { name: 'Clear filters' }));
    await waitFor(() => expect(currentUrl(router)).toBe('/dashboard'));
  });

  it('shows the score and trend as not available until snapshots exist', async () => {
    server.use(
      dashboardHandler([], () => ({
        ...dashboardFixture(),
        performanceScore: null,
        resolutionTrends: [],
      })),
    );
    renderApp('/dashboard');

    await screen.findByText('Total tickets', { selector: 'dt' });
    expect(kpi('Performance score')).toBe('—');
    expect(screen.getByText('Available once monthly snapshots exist')).toBeInTheDocument();
    expect(await screen.findByText('No trend yet')).toBeInTheDocument();
  });

  it('shows the error with a retry that reloads the figures', async () => {
    const user = userEvent.setup();
    server.use(dashboardFailure(403, 'You may not read this dashboard.'));
    renderApp('/dashboard');

    const alert = await screen.findByRole('alert');
    expect(within(alert).getByText('The dashboard could not be loaded')).toBeInTheDocument();
    expect(within(alert).getByText('You may not read this dashboard.')).toBeInTheDocument();

    server.use(dashboardHandler());
    await user.click(within(alert).getByRole('button', { name: 'Try again' }));
    expect(await screen.findByText('Total tickets', { selector: 'dt' })).toBeInTheDocument();
  });

  it.each(THEMES)('has no axe violations in the %s theme', async (theme) => {
    server.use(dashboardHandler());
    document.documentElement.dataset.theme = theme;
    const { container } = renderApp('/dashboard');
    await screen.findByText('Total tickets', { selector: 'dt' });

    // Charts included: wait for their lazy chunk before checking.
    await screen.findByRole('figure', { name: 'Resolution performance trend' });
    expect(await axeViolations(container)).toEqual([]);
  });
});
