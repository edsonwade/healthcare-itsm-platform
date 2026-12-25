import { fireEvent, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeAll, beforeEach, describe, expect, it, vi } from 'vitest';
import { clearAccessToken } from '@/lib/auth/tokenStore';
import { axeViolations, THEMES } from '@/test/a11y';
import {
  analyticsFailure,
  decliningTrends,
  emptyTrends,
  performanceFixture,
  performanceHandler,
  trendsHandler,
} from '@/test/msw/analyticsHandlers';
import { signedInHandlers, testUser } from '@/test/msw/authHandlers';
import { server } from '@/test/msw/server';
import { SUBCATEGORY_VPN } from '@/test/msw/ticketHandlers';
import { currentUrl, renderApp } from '@/test/renderApp';

/** Value of the figure `label` in the section `section`. */
function figure(section: string, label: string): string {
  const term = within(screen.getByRole('region', { name: section })).getByText(label, {
    selector: 'dt',
  });
  return term.parentElement?.querySelector('dd')?.textContent ?? '';
}

const chart = (name: string) => screen.findByRole('figure', { name });

const rowsOf = (container: HTMLElement) =>
  within(container)
    .getAllByRole('row')
    .map((row) => [...row.children].map((cell) => cell.textContent));

describe('PerformancePage', () => {
  beforeAll(async () => {
    // Lazy chunks: loaded up front so the first test does not wait for the cold transform.
    await import('../pages/PerformancePage');
    await import('../components/TrendCharts');
  });

  beforeEach(() => {
    // jsdom has no layout: give every chart a size, so Recharts draws its lines.
    vi.spyOn(Element.prototype, 'clientWidth', 'get').mockReturnValue(600);
    vi.spyOn(Element.prototype, 'clientHeight', 'get').mockReturnValue(200);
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
    server.use(performanceHandler(), trendsHandler());
  });

  afterEach(() => {
    vi.useRealTimers();
    vi.restoreAllMocks();
    vi.unstubAllGlobals();
    clearAccessToken();
    delete document.documentElement.dataset.theme;
  });

  it('shows the resolution, SLA, quality and workload figures', async () => {
    renderApp('/analytics');
    expect(
      await screen.findByText('Figures from 1 Dec 2026 to 15 Dec 2026 (Europe/Lisbon).'),
    ).toBeInTheDocument();

    expect(figure('Resolution', 'Tickets resolved')).toBe('4');
    expect(screen.getByText('5 resolutions')).toBeInTheDocument();
    expect(figure('Resolution', 'Average time')).toBe('7h 22m');
    expect(figure('Resolution', 'Median time')).toBe('2h 00m');
    expect(figure('Resolution', 'Fastest')).toBe('15m');
    expect(figure('Resolution', 'Within SLA')).toBe('3');
    expect(figure('Resolution', 'Outside SLA')).toBe('1');

    expect(figure('SLA', 'Compliance')).toBe('75.0%');
    expect(figure('SLA', 'Breaches')).toBe('2');
    expect(figure('SLA', 'Average SLA used')).toBe('82.3%');
    expect(figure('SLA', 'Near the deadline')).toBe('6');
    expect(figure('SLA', 'Past the deadline')).toBe('1');
    expect(rowsOf(screen.getByRole('table', { name: 'Compliance by priority' }))).toEqual([
      ['Priority', 'Within', 'Outside', 'Compliance'],
      ['P1 Critical', '0', '1', '0.0%'],
      ['P3 Medium', '3', '0', '100.0%'],
    ]);

    expect(figure('Quality', 'Reopened tickets')).toBe('1');
    expect(figure('Quality', 'Reopened share')).toBe('20.0%');
    expect(figure('Quality', 'First-time resolution')).toBe('60.0%');
    expect(figure('Quality', 'Effectiveness')).toBe('80.0%');
    expect(figure('Quality', 'Repeated incidents')).toBe('2');

    expect(figure('Workload', 'Assigned')).toBe('7');
    expect(figure('Workload', 'Under investigation')).toBe('3');
    expect(figure('Workload', 'Waiting')).toBe('2');
  });

  it('explains the score: value, weight and points of each component', async () => {
    renderApp('/analytics');
    expect(await screen.findByTestId('overall-score')).toHaveTextContent('68.8');
    expect(screen.getByText('out of 100, with weights version 2')).toBeInTheDocument();

    const [, ...rows] = rowsOf(screen.getByRole('table', { name: 'Score breakdown' }));
    expect(rows.map(([, ...values]) => values)).toEqual([
      ['60.0', '40%', '30.0'],
      ['100.0', '20%', '25.0'],
      ['80.0', '7%', '7.0'],
      ['60.0', '13%', '6.8'],
      ['No data', '20%', '—'],
    ]);
    expect(rows[0]?.[0]).toContain('SLA targets met');
    expect(screen.getByText(/its weight is shared among the others/)).toBeInTheDocument();
  });

  it('draws a downward trend when the results decline', async () => {
    renderApp('/analytics');
    const score = await chart('Score trend');

    // Said in words, with a sign that is not only a color, and drawn: the line goes down.
    expect(
      within(score).getByText('Score: 95.0 in Aug 2026, 60.0 in Nov 2026. Falling, a decline.'),
    ).toBeInTheDocument();
    const sign = score.querySelector('[data-direction]');
    expect(sign).toHaveAttribute('data-direction', 'FALLING');
    expect(sign).toHaveAttribute('data-outlook', 'worse');
    expect(sign?.querySelector('.lucide-trending-down')).not.toBeNull();

    // Three dots, left to right; in SVG a larger y is lower on the screen.
    const dots = [...score.querySelectorAll('circle.recharts-line-dot')].map((dot) => ({
      x: Number(dot.getAttribute('cx')),
      y: Number(dot.getAttribute('cy')),
    }));
    expect(dots).toHaveLength(3);
    expect(dots.map(({ x }) => x)).toEqual(dots.map(({ x }) => x).sort((a, b) => a - b));
    expect(dots.map(({ y }) => y)).toEqual(dots.map(({ y }) => y).sort((a, b) => a - b));
    expect(dots[0]?.y).toBeLessThan(dots[2]?.y ?? 0);
  });

  it('gives every chart a text summary and a data table', async () => {
    renderApp('/analytics');

    const score = await chart('Score trend');
    // October has no stored result: it keeps its place, without a value.
    expect(rowsOf(within(score).getByRole('table', { name: 'Score trend' }))).toEqual([
      ['Period', 'Score'],
      ['Aug 2026', '95.0'],
      ['Sep 2026', '90.0'],
      ['Oct 2026', '—'],
      ['Nov 2026', '60.0'],
    ]);

    const sla = await chart('SLA trend');
    expect(
      within(sla).getByText(
        'SLA compliance: 100.0% in Aug 2026, 50.0% in Nov 2026. Falling, a decline. ' +
          'SLA targets met: 100.0% in Aug 2026, 40.0% in Nov 2026. Falling, a decline.',
      ),
    ).toBeInTheDocument();
    expect(rowsOf(within(sla).getByRole('table')).at(-1)).toEqual(['Nov 2026', '50.0%', '40.0%']);

    const time = await chart('Resolution time trend');
    expect(
      within(time).getByText(
        'Median resolution time: 1h 00m in Aug 2026, 4h 00m in Nov 2026. Rising, a decline.',
      ),
    ).toBeInTheDocument();
    expect(within(time).getByRole('table')).toBeInTheDocument();

    const reopening = await chart('Reopening trend');
    expect(
      within(reopening).getByText(
        'Reopened share: 0.0% in Aug 2026, 25.0% in Nov 2026. Rising, a decline.',
      ),
    ).toBeInTheDocument();
    expect(within(reopening).getByRole('table')).toBeInTheDocument();

    const volume = await chart('Resolved per month');
    expect(within(volume).getByText('5 resolutions over 1 month.')).toBeInTheDocument();
    expect(rowsOf(within(volume).getByRole('table')).at(-1)).toEqual(['Dec 2026', '5']);
  });

  it('warns that the weights changed between the stored results', async () => {
    const changed = decliningTrends();
    changed.points = changed.points.map((point, index) => ({
      ...point,
      configVersion: index < 2 ? 1 : 2,
    }));
    server.use(trendsHandler([], () => changed));
    renderApp('/analytics');
    expect(
      await screen.findByText(/The score weights changed during these periods \(versions 1, 2\)/),
    ).toBeInTheDocument();
  });

  it('sends the filters of the URL and says which ones the trends leave out', async () => {
    const figures: URL[] = [];
    const trends: URL[] = [];
    server.use(performanceHandler(figures), trendsHandler(trends));
    renderApp(
      `/analytics?from=2026-11-01&to=2026-11-30&priority=P1&categoryId=${SUBCATEGORY_VPN}&resolutionStatus=RESOLVED`,
    );

    await chart('Score trend');
    expect(figures.at(-1)?.search).toBe(
      `?from=2026-11-01&to=2026-11-30&priority=P1&categoryId=${SUBCATEGORY_VPN}&resolutionStatus=RESOLVED`,
    );
    expect(trends.at(-1)?.search).toBe('?period=MONTH&from=2026-11-01&to=2026-11-30');
    expect(
      screen.getByText(/the priority, category and status filters do not apply here/),
    ).toBeInTheDocument();
    expect(screen.getByLabelText('From')).toHaveValue('2026-11-01');
    expect(screen.getByRole('checkbox', { name: 'P1 Critical' })).toBeChecked();
    expect(screen.getByLabelText('Resolution status')).toHaveValue('RESOLVED');
    expect(await screen.findByRole('option', { name: 'Network / VPN' })).toBeInTheDocument();
    await waitFor(() => expect(screen.getByLabelText('Category')).toHaveValue(SUBCATEGORY_VPN));
  });

  it('writes filter changes to the URL, asks again and can clear them', async () => {
    const user = userEvent.setup();
    const figures: URL[] = [];
    const trends: URL[] = [];
    server.use(performanceHandler(figures), trendsHandler(trends));
    const { router } = renderApp('/analytics');
    await chart('Resolved per month');
    expect(figures.at(-1)?.search).toBe('');
    expect(trends.at(-1)?.search).toBe('?period=MONTH');

    // Weeks: other stored results, and the figures already received grouped by week.
    await user.selectOptions(screen.getByLabelText('Group by'), 'WEEK');
    const volume = await chart('Resolved per week');
    expect(within(volume).getByText('5 resolutions over 3 weeks.')).toBeInTheDocument();
    await waitFor(() => expect(trends.at(-1)?.search).toBe('?period=WEEK'));
    expect(figures).toHaveLength(1);

    await user.click(screen.getByRole('checkbox', { name: 'P2 High' }));
    fireEvent.change(screen.getByLabelText('From'), { target: { value: '2026-12-01' } });
    await waitFor(() =>
      expect(currentUrl(router)).toBe('/analytics?from=2026-12-01&priority=P2&period=WEEK'),
    );
    await waitFor(() => expect(figures.at(-1)?.search).toBe('?from=2026-12-01&priority=P2'));
    // Without an end, the trend runs until today.
    await waitFor(() =>
      expect(trends.at(-1)?.search).toBe('?period=WEEK&from=2026-12-01&to=2026-12-15'),
    );

    await user.click(screen.getByRole('button', { name: 'Clear filters' }));
    await waitFor(() => expect(currentUrl(router)).toBe('/analytics?period=WEEK'));
  });

  it('reports an inverted date range and sends no request', async () => {
    const requests: URL[] = [];
    server.use(performanceHandler(requests), trendsHandler(requests));
    renderApp('/analytics?from=2026-12-02&to=2026-12-01');
    expect(
      await screen.findByText('The start date must be on or before the end date.'),
    ).toBeInTheDocument();
    expect(screen.getByLabelText('To')).toHaveAttribute('aria-invalid', 'true');
    expect(requests).toHaveLength(0);
  });

  it('explains a missing score and missing trends, and still shows the figures', async () => {
    server.use(
      performanceHandler([], () => ({ ...performanceFixture(), score: null })),
      trendsHandler([], emptyTrends),
    );
    renderApp('/analytics');
    expect(await screen.findByText('No score yet')).toBeInTheDocument();
    expect(await screen.findByText('No trend yet')).toBeInTheDocument();
    expect(figure('Resolution', 'Tickets resolved')).toBe('4');
  });

  it('shows no value, not zero, for what could not be measured', async () => {
    const quiet = performanceFixture();
    quiet.resolution = {
      ticketsResolved: 0,
      resolutions: 0,
      averageSeconds: null,
      medianSeconds: null,
      fastestSeconds: null,
      withinSla: 0,
      outsideSla: 0,
    };
    quiet.sla.compliancePct = null;
    quiet.sla.byPriority = [];
    quiet.score = { configVersion: 1, overall: null, breakdown: [] };
    server.use(performanceHandler([], () => quiet));
    renderApp('/analytics');
    expect(await screen.findByText('Nothing to measure in this period.')).toBeInTheDocument();
    expect(figure('Resolution', 'Median time')).toBe('—');
    expect(figure('SLA', 'Compliance')).toBe('—');
    expect(screen.queryByRole('table', { name: 'Compliance by priority' })).toBeNull();
  });

  it('shows each failure with its own retry', async () => {
    const user = userEvent.setup();
    server.use(
      analyticsFailure('performance', 403, 'Your account is not linked to an analyst.'),
      trendsHandler(),
    );
    renderApp('/analytics');
    const alert = await screen.findByRole('alert');
    expect(
      within(alert).getByText('Your account is not linked to an analyst.'),
    ).toBeInTheDocument();
    expect(await chart('Score trend')).toBeInTheDocument();

    server.use(performanceHandler());
    await user.click(within(alert).getByRole('button', { name: 'Try again' }));
    expect(await screen.findByTestId('overall-score')).toBeInTheDocument();
  });

  it('keeps the figures when only the trends fail', async () => {
    server.use(analyticsFailure('trends', 403, 'Trends refused.'));
    renderApp('/analytics');
    expect(await screen.findByText('Trends refused.')).toBeInTheDocument();
    expect(await screen.findByTestId('overall-score')).toBeInTheDocument();
  });

  it('tells a viewer why there is nothing to see, without asking the API', async () => {
    const requests: URL[] = [];
    server.use(
      ...signedInHandlers({ ...testUser, role: 'VIEWER' }),
      performanceHandler(requests),
      trendsHandler(requests),
    );
    renderApp('/analytics');
    expect(await screen.findByText('Not available to viewers')).toBeInTheDocument();
    expect(screen.queryByRole('region', { name: 'Filters' })).toBeNull();
    expect(requests).toHaveLength(0);
  });

  it.each(THEMES)('has no axe violations in the %s theme', async (theme) => {
    document.documentElement.dataset.theme = theme;
    const { container } = renderApp('/analytics');
    await screen.findByTestId('overall-score');
    await chart('Resolved per month');
    await chart('Reopening trend');
    expect(await axeViolations(container)).toEqual([]);
  });
});
