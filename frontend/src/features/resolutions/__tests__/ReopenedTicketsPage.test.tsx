import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http as rest, HttpResponse } from 'msw';
import { afterEach, beforeAll, describe, expect, it } from 'vitest';
import { clearAccessToken } from '@/lib/auth/tokenStore';
import { axeViolations, THEMES } from '@/test/a11y';
import { reopenedTicketFixture } from '@/test/msw/resolutionHandlers';
import { api, server } from '@/test/msw/server';
import { pageOf, problem, TICKET_ID, TICKET_ID_2 } from '@/test/msw/ticketHandlers';
import { currentUrl, renderApp } from '@/test/renderApp';
import type { ReopenedTicket } from '../types';

const PATH = '/tickets/reopened';

/** Answers every page request with `tickets` out of `total`; returns the query strings received. */
function serve(tickets: ReopenedTicket[], total = tickets.length): string[] {
  const seen: string[] = [];
  server.use(
    rest.get(api(PATH), ({ request }) => {
      const url = new URL(request.url);
      seen.push(url.search);
      return HttpResponse.json(pageOf(tickets, Number(url.searchParams.get('page')), 20, total));
    }),
  );
  return seen;
}

const card = (name: RegExp) => screen.findByRole('article', { name });

/** The part of a card under the given h3. */
const section = (item: HTMLElement, title: string) =>
  within(item).getByRole('heading', { level: 3, name: title }).parentElement as HTMLElement;

const valueOf = (item: HTMLElement, label: string) =>
  within(item).getByText(label, { selector: 'dt' }).nextElementSibling;

describe('ReopenedTicketsPage', () => {
  beforeAll(async () => {
    await import('../pages/ReopenedTicketsPage');
  });

  afterEach(() => {
    clearAccessToken();
    delete document.documentElement.dataset.theme;
  });

  it('shows every field of Doc §3.7', async () => {
    serve([reopenedTicketFixture()]);
    renderApp(PATH);
    const item = await card(/EV-1001 VPN drops every hour/);

    expect(within(item).getByRole('link', { name: 'EV-1001' })).toHaveAttribute(
      'href',
      `/tickets/${TICKET_ID}`,
    );
    expect(within(item).getByText('The VPN client disconnects.')).toBeInTheDocument();
    expect(within(item).getByText('ERR_TUNNEL_CLOSED')).toBeInTheDocument();
    expect(within(item).getByText('In progress')).toBeInTheDocument();
    expect(within(item).getByText('Reopened once')).toBeInTheDocument();
    expect(valueOf(item, 'Reopened')).toHaveTextContent('16 Dec 2026, 08:00');
    expect(valueOf(item, 'Reason for reopening')).toHaveTextContent('It dropped again.');

    const sla = section(item, 'Previous SLA performance');
    expect(within(sla).getByText('Resolved within SLA')).toBeInTheDocument();
    expect(valueOf(sla, 'Time used')).toHaveTextContent('2h 30m of 4h 00m');
    expect(within(sla).queryByText('Over target by')).not.toBeInTheDocument();

    const resolution = section(item, 'Previous resolution');
    expect(valueOf(resolution, 'Summary')).toHaveTextContent('Raised the rekey timer.');
    expect(valueOf(resolution, 'Root cause')).toHaveTextContent('Rekey interval too short.');
    expect(valueOf(resolution, 'Solution')).toHaveTextContent('New gateway profile.');
    expect(valueOf(resolution, 'Resolved after')).toHaveTextContent('3h 05m');

    const before = section(item, 'Previous investigation');
    expect(within(before).getByText('Gateway logs')).toBeInTheDocument();
    expect(valueOf(before, 'Findings')).toHaveTextContent('The tunnel closes on rekey.');
    const now = section(item, 'Current investigation');
    expect(within(now).getByText('Client version check')).toBeInTheDocument();
    expect(now).toHaveTextContent('Open, started · 16 Dec 2026, 08:30');
  });

  it('highlights tickets reopened twice or more, with a label, and only those', async () => {
    serve([
      reopenedTicketFixture({ easyVistaReference: 'EV-1', ticketId: 'one', reopenCount: 1 }),
      reopenedTicketFixture({ easyVistaReference: 'EV-2', ticketId: 'two', reopenCount: 2 }),
      reopenedTicketFixture({ easyVistaReference: 'EV-5', ticketId: 'five', reopenCount: 5 }),
    ]);
    renderApp(PATH);

    const once = await card(/EV-1 /);
    expect(within(once).getByText('Reopened once')).toBeInTheDocument();
    expect(within(once).queryByText(/Multiple reopenings/)).not.toBeInTheDocument();
    expect(once).not.toHaveClass('border-foreground');

    const twice = await card(/EV-2 /);
    expect(within(twice).getByText('Multiple reopenings: 2')).toBeInTheDocument();
    expect(twice).toHaveClass('border-2', 'border-foreground');

    const fiveTimes = await card(/EV-5 /);
    expect(within(fiveTimes).getByText('Multiple reopenings: 5')).toBeInTheDocument();
    expect(fiveTimes).toHaveClass('border-2', 'border-foreground');
  });

  it('shows by how much the previous cycle missed its SLA', async () => {
    const ticket = reopenedTicketFixture();
    serve([
      {
        ...ticket,
        previousCycle: ticket.previousCycle && {
          ...ticket.previousCycle,
          sla: {
            state: 'RESOLVED_OUTSIDE_SLA',
            targetSeconds: 14_400,
            deadlineAt: '2026-12-15T13:30:00Z',
            consumedSeconds: 18_300,
            waitingSeconds: 0,
            breachedAt: '2026-12-15T13:30:00Z',
          },
        },
      },
    ]);
    renderApp(PATH);
    const sla = section(await card(/EV-1001/), 'Previous SLA performance');
    expect(within(sla).getByText('Resolved outside SLA')).toBeInTheDocument();
    expect(valueOf(sla, 'Time used')).toHaveTextContent('5h 05m of 4h 00m');
    expect(valueOf(sla, 'Over target by')).toHaveTextContent('1h 05m');
    expect(valueOf(sla, 'Breached')).toHaveTextContent('15 Dec 2026, 13:30');
  });

  it('says what was not recorded instead of leaving gaps', async () => {
    serve([
      reopenedTicketFixture({
        originalProblem: { subject: 'Printer offline', description: null, errorMessage: null },
        reopenReason: null,
        previousCycle: null,
        previousInvestigation: null,
        currentInvestigation: null,
      }),
    ]);
    renderApp(PATH);
    const item = await card(/Printer offline/);
    expect(within(item).queryByText('Original problem')).not.toBeInTheDocument();
    expect(valueOf(item, 'Reason for reopening')).toHaveTextContent('—');
    expect(within(item).getByText('No SLA was recorded.')).toBeInTheDocument();
    expect(within(item).getByText('No resolution was recorded.')).toBeInTheDocument();
    expect(within(item).getAllByText('No investigation was recorded.')).toHaveLength(2);
  });

  it('shows no times for a cycle without an SLA policy', async () => {
    const ticket = reopenedTicketFixture();
    serve([
      {
        ...ticket,
        previousCycle: ticket.previousCycle && {
          ...ticket.previousCycle,
          sla: {
            state: 'NOT_CONFIGURED',
            targetSeconds: null,
            deadlineAt: null,
            consumedSeconds: 0,
            waitingSeconds: 0,
            breachedAt: null,
          },
        },
      },
    ]);
    renderApp(PATH);
    const sla = section(await card(/EV-1001/), 'Previous SLA performance');
    expect(within(sla).getByText('SLA not configured')).toBeInTheDocument();
    expect(within(sla).queryByText('Time used')).not.toBeInTheDocument();
  });

  it('keeps the server order and pages through the URL', async () => {
    const user = userEvent.setup();
    const seen = serve(
      [
        reopenedTicketFixture({ easyVistaReference: 'EV-9' }),
        reopenedTicketFixture({ easyVistaReference: 'EV-3', ticketId: TICKET_ID_2 }),
      ],
      45,
    );
    const { router } = renderApp(PATH);
    await screen.findByText(/Page 1 of 3 · 45 tickets/);
    expect(seen[0]).toBe('?page=0&size=20');
    expect(
      within(screen.getByRole('list', { name: 'Reopened tickets' }))
        .getAllByRole('link')
        .map((link) => link.textContent),
    ).toEqual(['EV-9', 'EV-3']);
    expect(screen.getByRole('button', { name: 'Previous' })).toBeDisabled();

    await user.click(screen.getByRole('button', { name: 'Next' }));
    await screen.findByText(/Page 2 of 3/);
    expect(currentUrl(router)).toBe(`${PATH}?page=2`);
    expect(seen.at(-1)).toBe('?page=1&size=20');

    await user.click(screen.getByRole('button', { name: 'Previous' }));
    await waitFor(() => expect(currentUrl(router)).toBe(PATH));
  });

  it('leads back from a page past the end', async () => {
    const user = userEvent.setup();
    serve([], 25);
    const { router } = renderApp(`${PATH}?page=9`);
    expect(await screen.findByText('Nothing on this page')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Next' })).toBeDisabled();
    await user.click(screen.getByRole('button', { name: 'Previous' }));
    await waitFor(() => expect(currentUrl(router)).toBe(`${PATH}?page=2`));
  });

  it('reads a malformed page number as page 1', async () => {
    const seen = serve([reopenedTicketFixture()]);
    renderApp(`${PATH}?page=-4x`);
    await card(/EV-1001/);
    expect(seen).toEqual(['?page=0&size=20']);
  });

  it('shows the empty state with the next action', async () => {
    serve([]);
    renderApp(PATH);
    expect(await screen.findByText('No reopened tickets')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'See all tickets' })).toHaveAttribute(
      'href',
      '/tickets',
    );
    expect(screen.queryByRole('navigation', { name: 'Pagination' })).not.toBeInTheDocument();
  });

  it('shows the API error and retries', async () => {
    const user = userEvent.setup();
    let calls = 0;
    server.use(
      rest.get(api(PATH), () => {
        calls += 1;
        return calls === 1
          ? problem(400, 'The page could not be read.')
          : HttpResponse.json(pageOf([reopenedTicketFixture()]));
      }),
    );
    renderApp(PATH);
    const alert = await screen.findByRole('alert');
    expect(alert).toHaveTextContent('The page could not be read.');
    await user.click(within(alert).getByRole('button', { name: 'Try again' }));
    expect(await card(/EV-1001/)).toBeInTheDocument();
  });

  it('is reached from the tickets tabs', async () => {
    const user = userEvent.setup();
    serve([reopenedTicketFixture()]);
    const { router } = renderApp('/tickets');
    const nav = await screen.findByRole('navigation', { name: 'Section' });
    await user.click(within(nav).getByRole('link', { name: 'Reopened' }));
    expect(
      await screen.findByRole('heading', { level: 1, name: 'Reopened tickets' }),
    ).toBeInTheDocument();
    expect(currentUrl(router)).toBe(PATH);
  });

  it.each(THEMES)('has no axe violations in the %s theme', async (theme) => {
    document.documentElement.dataset.theme = theme;
    serve([
      reopenedTicketFixture(),
      reopenedTicketFixture({ ticketId: TICKET_ID_2, easyVistaReference: 'EV-2', reopenCount: 3 }),
    ]);
    renderApp(PATH);
    await card(/EV-2 /);
    expect(await axeViolations(document.body)).toEqual([]);
  });
});
