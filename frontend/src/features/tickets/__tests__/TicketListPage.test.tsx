import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http as rest, HttpResponse } from 'msw';
import { afterEach, beforeAll, describe, expect, it } from 'vitest';
import { clearAccessToken } from '@/lib/auth/tokenStore';
import { axeViolations, THEMES } from '@/test/a11y';
import { signedInHandlers, testUser } from '@/test/msw/authHandlers';
import { api, server } from '@/test/msw/server';
import {
  pageOf,
  problem,
  summaryOf,
  ticketFixture,
  ticketsPageFixture,
  TICKET_ID,
} from '@/test/msw/ticketHandlers';
import { currentUrl, renderApp } from '@/test/renderApp';

/** Records the query string of every `GET /tickets` and answers with `body`. */
function recordList(seen: string[], body = ticketsPageFixture()) {
  server.use(
    rest.get(api('/tickets'), ({ request }) => {
      seen.push(new URL(request.url).search);
      return HttpResponse.json(body);
    }),
  );
}

describe('TicketListPage', () => {
  beforeAll(async () => {
    await import('../pages/TicketListPage');
  });

  afterEach(() => {
    clearAccessToken();
    delete document.documentElement.dataset.theme;
  });

  it('lists tickets with reference, priority, status, category and dates', async () => {
    renderApp('/tickets');
    const table = await screen.findByRole('table', { name: 'Tickets' });
    const rows = within(table).getAllByRole('row');
    expect(rows).toHaveLength(3);

    const first = within(rows[1] as HTMLElement);
    expect(first.getByRole('link', { name: 'EV-1001' })).toHaveAttribute(
      'href',
      `/tickets/${TICKET_ID}`,
    );
    expect(first.getByText('VPN drops every hour')).toBeInTheDocument();
    expect(first.getByText('High')).toBeInTheDocument();
    expect(first.getByText('In progress')).toBeInTheDocument();
    expect(first.getByText('15 Dec 2026, 09:30')).toBeInTheDocument();
    expect(first.getByRole('button', { name: 'Add EV-1001 to favorites' })).toHaveAttribute(
      'aria-pressed',
      'false',
    );

    const second = within(rows[2] as HTMLElement);
    expect(second.getByRole('button', { name: 'Remove EV-1002 from favorites' })).toHaveAttribute(
      'aria-pressed',
      'true',
    );
    expect(screen.getByText(/Page 1 of 1 · 2 tickets/)).toBeInTheDocument();
  });

  it('opens the details beside the list from the subject, and closes them', async () => {
    const user = userEvent.setup();
    renderApp('/tickets');
    await user.click(await screen.findByRole('button', { name: 'VPN drops every hour' }));
    const panel = screen.getByRole('region', { name: 'VPN drops every hour' });
    expect(await within(panel).findByText('Network / VPN')).toBeInTheDocument();
    expect(within(panel).getByText('Email do Requerente')).toBeInTheDocument();
    expect(within(panel).getByRole('link', { name: 'Open the ticket' })).toHaveAttribute(
      'href',
      `/tickets/${TICKET_ID}`,
    );

    await user.click(within(panel).getByRole('button', { name: 'Close details' }));
    expect(screen.queryByRole('region', { name: 'VPN drops every hour' })).not.toBeInTheDocument();
  });

  it('sends the URL filters to the API and keeps filter changes in the URL', async () => {
    const user = userEvent.setup();
    const seen: string[] = [];
    recordList(seen);
    const { router } = renderApp('/tickets?priority=P1&sort=subject,asc');
    await screen.findByRole('table', { name: 'Tickets' });
    expect(seen[0]).toBe('?priority=P1&page=0&size=20&sort=subject%2Casc');

    await user.click(screen.getByRole('checkbox', { name: 'Waiting' }));
    await waitFor(() =>
      expect(currentUrl(router)).toBe('/tickets?status=WAITING&priority=P1&sort=subject%2Casc'),
    );
    await waitFor(() => expect(seen.at(-1)).toContain('status=WAITING'));

    await user.type(screen.getByRole('searchbox', { name: 'Search' }), 'printer{Enter}');
    await waitFor(() => expect(currentUrl(router)).toContain('q=printer'));
    await waitFor(() => expect(seen.at(-1)).toContain('q=printer'));

    await user.click(screen.getByText('More filters'));
    await user.click(screen.getByRole('checkbox', { name: 'Favorites only' }));
    await waitFor(() => expect(currentUrl(router)).toContain('favorites=true'));
  });

  it('pages through the results', async () => {
    const user = userEvent.setup();
    const seen: string[] = [];
    recordList(seen, pageOf([summaryOf(ticketFixture())], 0, 20, 45));
    const { router } = renderApp('/tickets');
    await screen.findByText(/Page 1 of 3 · 45 tickets/);
    expect(screen.getByRole('button', { name: 'Previous' })).toBeDisabled();

    await user.click(screen.getByRole('button', { name: 'Next' }));
    await waitFor(() => expect(currentUrl(router)).toBe('/tickets?page=2'));
    await waitFor(() => expect(seen.at(-1)).toContain('page=1&size=20'));
  });

  it('shows the empty state with the next action', async () => {
    recordList([], pageOf([]));
    renderApp('/tickets');
    expect(await screen.findByText('No tickets yet')).toBeInTheDocument();
    expect(
      screen
        .getAllByRole('link', { name: 'Register ticket' })
        .every((link) => link.getAttribute('href')?.endsWith('/tickets/new')),
    ).toBe(true);
  });

  it('offers to clear filters when nothing matches', async () => {
    const user = userEvent.setup();
    recordList([], pageOf([]));
    const { router } = renderApp('/tickets?status=REOPENED');
    expect(await screen.findByText('No tickets match these filters')).toBeInTheDocument();
    await user.click(screen.getAllByRole('button', { name: 'Clear filters' })[0] as HTMLElement);
    await waitFor(() => expect(currentUrl(router)).toBe('/tickets'));
  });

  it('shows the API error and retries', async () => {
    const user = userEvent.setup();
    let calls = 0;
    // A client error: React Query does not retry it on its own (lib/api/queryClient.ts).
    server.use(
      rest.get(api('/tickets'), () => {
        calls += 1;
        return calls === 1
          ? problem(400, "Tickets cannot be sorted by 'secret'.")
          : HttpResponse.json(ticketsPageFixture());
      }),
    );
    renderApp('/tickets');
    const alert = await screen.findByRole('alert');
    expect(alert).toHaveTextContent("Tickets cannot be sorted by 'secret'.");
    await user.click(within(alert).getByRole('button', { name: 'Try again' }));
    expect(await screen.findByRole('table', { name: 'Tickets' })).toBeInTheDocument();
  });

  it('hides the register action from a read-only role', async () => {
    server.use(...signedInHandlers({ ...testUser, role: 'VIEWER' }));
    renderApp('/tickets');
    await screen.findByRole('table', { name: 'Tickets' });
    expect(screen.queryByRole('link', { name: 'Register ticket' })).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Add EV-1001 to favorites' })).toBeDisabled();
  });

  it.each(THEMES)('has no axe violations in the %s theme', async (theme) => {
    document.documentElement.dataset.theme = theme;
    renderApp('/tickets');
    await screen.findByRole('table', { name: 'Tickets' });
    await userEvent.click(screen.getByRole('button', { name: 'VPN drops every hour' }));
    expect(await axeViolations(document.body)).toEqual([]);
  });
});
