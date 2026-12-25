import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http as rest, HttpResponse } from 'msw';
import { afterEach, beforeAll, describe, expect, it } from 'vitest';
import { clearAccessToken } from '@/lib/auth/tokenStore';
import { axeViolations, THEMES } from '@/test/a11y';
import { signedInHandlers, testUser } from '@/test/msw/authHandlers';
import { ARTICLE_ID } from '@/test/msw/knowledgeHandlers';
import { similarTicketsFixture } from '@/test/msw/searchHandlers';
import { api, server } from '@/test/msw/server';
import { problem, TICKET_ID, TICKET_ID_2 } from '@/test/msw/ticketHandlers';
import { renderApp } from '@/test/renderApp';

const detailPath = `/tickets/${TICKET_ID}`;
const similarUrl = () => api(`/tickets/${TICKET_ID}/similar`);

/** On the ticket page, where the analyst lands right after registering a ticket. */
describe('SimilarTicketsPanel', () => {
  beforeAll(async () => {
    await import('@/features/tickets/pages/TicketDetailPage');
  });

  afterEach(() => {
    clearAccessToken();
    delete document.documentElement.dataset.theme;
  });

  const serveCases = () =>
    server.use(rest.get(similarUrl(), () => HttpResponse.json(similarTicketsFixture())));

  const findPanel = () => screen.findByRole('region', { name: 'Similar resolved tickets' });

  /** The cases, once the names of categories and tags are known. */
  async function findCases(): Promise<[HTMLElement, HTMLElement]> {
    const list = await within(await findPanel()).findByRole('list', {
      name: 'Similar resolved tickets',
    });
    await waitFor(() => expect(list).toHaveTextContent('tag urgent'));
    await waitFor(() => expect(list).toHaveTextContent('category Network / VPN'));
    expect(list.children).toHaveLength(2);
    return [...list.children] as [HTMLElement, HTMLElement];
  }

  /** The value shown for a term. */
  const valueOf = (item: HTMLElement, term: string) =>
    within(item).getByText(term, { selector: 'dt' }).nextElementSibling;

  it('says why each case matches', async () => {
    serveCases();
    renderApp(detailPath);
    const [first, second] = await findCases();
    expect(first).toHaveTextContent(
      'Why it matches: same words VPN, drops, ERR_TUNNEL_CLOSED · same category Network / VPN · same tag urgent',
    );
    expect(second).toHaveTextContent('Why it matches: same word VPN');
    expect(second).not.toHaveTextContent('category');
  });

  it('shows the problem, cause, resolution, articles, duration and SLA outcome', async () => {
    serveCases();
    renderApp(detailPath);
    const [first, second] = await findCases();

    expect(within(first).getByRole('link', { name: 'VPN tunnel drops at night' })).toHaveAttribute(
      'href',
      `/tickets/${TICKET_ID_2}?tab=resolutions`,
    );
    expect(first).toHaveTextContent('EV-0907');
    expect(valueOf(first, 'Original problem')).toHaveTextContent(
      'The tunnel closes after an hour.',
    );
    expect(valueOf(first, 'Original problem')).toHaveTextContent('ERR_TUNNEL_CLOSED (code 809)');
    expect(valueOf(first, 'Root cause')).toHaveTextContent('The rekey timer was too short.');
    expect(valueOf(first, 'Resolution')).toHaveTextContent('New gateway profile.');
    expect(valueOf(first, 'Resolution')).toHaveTextContent('Import profile 7 on the gateway.');
    expect(within(first).getByRole('link', { name: 'Keep a VPN tunnel open' })).toHaveAttribute(
      'href',
      `/knowledge/${ARTICLE_ID}`,
    );
    expect(valueOf(first, 'Time to resolve')).toHaveTextContent('1d 03h 05m');
    expect(valueOf(first, 'SLA time used')).toHaveTextContent('4h 00m');
    expect(valueOf(first, 'SLA outcome')).toHaveTextContent('Resolved within SLA');
    expect(valueOf(first, 'Resolved')).toHaveTextContent('3 Nov 2026, 10:00');

    expect(valueOf(second, 'Original problem')).toHaveTextContent('Not recorded');
    expect(valueOf(second, 'Root cause')).toHaveTextContent('Not recorded');
    expect(valueOf(second, 'Knowledge articles')).toHaveTextContent('None');
    expect(valueOf(second, 'SLA time used')).toHaveTextContent('—');
  });

  it('is for reference only: it offers no action and sends nothing', async () => {
    const writes: string[] = [];
    const record = ({ request }: { request: Request }) => {
      if (request.method !== 'GET' && !request.url.includes('/auth/')) writes.push(request.url);
    };
    server.events.on('request:start', record);
    serveCases();
    renderApp(detailPath);
    await findCases();
    const panel = await findPanel();
    expect(within(panel).getByText('For reference only')).toBeInTheDocument();
    expect(within(panel).queryByRole('button')).not.toBeInTheDocument();
    expect(writes).toEqual([]);
    server.events.removeListener('request:start', record);
  });

  it('is shown to a viewer too', async () => {
    server.use(...signedInHandlers({ ...testUser, role: 'VIEWER' }));
    serveCases();
    renderApp(detailPath);
    expect(await findCases()).toHaveLength(2);
  });

  it('says so when nothing is similar, and leads to the search', async () => {
    renderApp(detailPath);
    const panel = await findPanel();
    expect(await within(panel).findByText('No similar resolved tickets')).toBeInTheDocument();
    expect(within(panel).getByRole('link', { name: 'Search all records' })).toHaveAttribute(
      'href',
      '/search',
    );
  });

  it('shows an error with a retry and keeps the rest of the ticket', async () => {
    const user = userEvent.setup();
    let calls = 0;
    server.use(
      rest.get(similarUrl(), () => {
        calls += 1;
        return calls === 1
          ? problem(403, 'Not allowed.')
          : HttpResponse.json(similarTicketsFixture());
      }),
    );
    renderApp(detailPath);
    const alert = await screen.findByRole('alert');
    expect(alert).toHaveTextContent('Not allowed.');
    expect(screen.getByText('The VPN client disconnects.')).toBeInTheDocument();
    await user.click(within(alert).getByRole('button', { name: 'Try again' }));
    expect(await findCases()).toHaveLength(2);
  });

  it.each(THEMES)('has no axe violations in the %s theme', async (theme) => {
    document.documentElement.dataset.theme = theme;
    serveCases();
    renderApp(detailPath);
    await findCases();
    expect(await axeViolations(document.body)).toEqual([]);
  });
});
