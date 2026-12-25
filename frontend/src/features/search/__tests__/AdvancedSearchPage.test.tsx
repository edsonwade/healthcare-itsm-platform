import { fireEvent, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { delay, http as rest, HttpResponse } from 'msw';
import { afterEach, beforeAll, describe, expect, it } from 'vitest';
import { clearAccessToken } from '@/lib/auth/tokenStore';
import { axeViolations, THEMES } from '@/test/a11y';
import { ARTICLE_ID } from '@/test/msw/knowledgeHandlers';
import { searchHitsFixture } from '@/test/msw/searchHandlers';
import { api, server } from '@/test/msw/server';
import { pageOf, problem, SUBCATEGORY_VPN, TAG_VIP, TICKET_ID } from '@/test/msw/ticketHandlers';
import { currentUrl, renderApp } from '@/test/renderApp';
import type { SearchHit } from '../types';

/** Answers every search with `hits` out of `total`; returns the queries received. */
function serve(hits: SearchHit[], total = hits.length): URLSearchParams[] {
  const seen: URLSearchParams[] = [];
  server.use(
    rest.get(api('/search'), ({ request }) => {
      const params = new URL(request.url).searchParams;
      seen.push(params);
      return HttpResponse.json(pageOf(hits, Number(params.get('page')), 20, total));
    }),
  );
  return seen;
}

const marked = (element: HTMLElement) =>
  [...element.querySelectorAll('mark')].map((mark) => mark.textContent);

const searchBox = () => screen.getByRole('searchbox', { name: 'Search' });

describe('AdvancedSearchPage', () => {
  beforeAll(async () => {
    await import('../pages/AdvancedSearchPage');
  });

  afterEach(() => {
    clearAccessToken();
    delete document.documentElement.dataset.theme;
  });

  it('explains how to search before the first search, without asking the server', async () => {
    const user = userEvent.setup();
    const seen = serve(searchHitsFixture());
    const { router } = renderApp('/search');
    expect(await screen.findByText('What are you looking for?')).toBeInTheDocument();
    const tips = screen.getByRole('list', { name: 'Search tips' });
    expect(within(tips).getByText('"rekey timer"')).toBeInTheDocument();
    expect(seen).toEqual([]);

    await user.type(searchBox(), ' vpn {Enter}');
    expect(await screen.findByRole('list', { name: 'Results' })).toBeInTheDocument();
    expect(currentUrl(router)).toBe('/search?q=vpn');
    expect(seen.map(String)).toEqual(['q=vpn&page=0&size=20']);
  });

  it('shows each kind of match, where it leads and the searched words marked', async () => {
    serve(searchHitsFixture());
    renderApp('/search?q=vpn+%22rekey+timer%22+-client');
    const list = await screen.findByRole('list', { name: 'Results' });
    const [ticket, investigation, resolution, article] = within(list).getAllByRole('listitem') as [
      HTMLElement,
      HTMLElement,
      HTMLElement,
      HTMLElement,
    ];

    expect(within(ticket).getByText('Ticket')).toBeInTheDocument();
    expect(within(ticket).getByRole('link', { name: 'VPN drops every hour' })).toHaveAttribute(
      'href',
      `/tickets/${TICKET_ID}`,
    );
    expect(within(ticket).getByText('EV-1001')).toBeInTheDocument();
    expect(within(ticket).getByText('Resolved')).toBeInTheDocument();
    expect(ticket).toHaveTextContent('P2 High');
    expect(ticket).toHaveTextContent('Received 15 Dec 2026, 09:30');
    await waitFor(() => expect(ticket).toHaveTextContent('Network / VPN'));
    expect(marked(ticket)).toEqual(['VPN', 'VPN']);

    expect(within(investigation).getByRole('link')).toHaveAttribute(
      'href',
      `/tickets/${TICKET_ID}?tab=investigations`,
    );
    expect(investigation).toHaveTextContent('EV-1001 · VPN drops every hour');
    expect(marked(investigation)).toEqual(['rekey timer', 'vpn']);

    expect(within(resolution).getByRole('link')).toHaveAttribute(
      'href',
      `/tickets/${TICKET_ID}?tab=resolutions`,
    );
    expect(within(article).getByRole('link', { name: 'Keep a VPN tunnel open' })).toHaveAttribute(
      'href',
      `/knowledge/${ARTICLE_ID}`,
    );
    expect(within(article).getByText('Published')).toBeInTheDocument();
    expect(marked(article)).toEqual(['VPN']);
    expect(screen.getByText('4 results')).toBeInTheDocument();
  });

  it('marks the reference it was searched by', async () => {
    serve(searchHitsFixture().slice(0, 1));
    renderApp('/search?q=ev-1001');
    expect(marked(await screen.findByRole('list', { name: 'Results' }))).toEqual(['EV-1001']);
  });

  it('keeps every filter in the URL and sends it', async () => {
    const user = userEvent.setup();
    const seen = serve(searchHitsFixture());
    const { router } = renderApp('/search?q=vpn&page=2');
    await screen.findByRole('list', { name: 'Results' });
    await screen.findByRole('option', { name: 'Network / VPN' });

    await user.click(screen.getByRole('checkbox', { name: 'Tickets' }));
    await user.click(screen.getByRole('checkbox', { name: 'Resolutions' }));
    await user.click(screen.getByRole('checkbox', { name: 'Resolved' }));
    await user.click(screen.getByRole('checkbox', { name: 'P2 High' }));
    await user.selectOptions(screen.getByRole('combobox', { name: 'Category' }), 'Network / VPN');
    await user.selectOptions(screen.getByRole('combobox', { name: 'Tag' }), 'vip');
    await user.click(screen.getByRole('checkbox', { name: 'Include archived' }));
    await user.selectOptions(screen.getByRole('combobox', { name: 'Sort by' }), 'Newest first');

    const filters =
      'q=vpn&source=TICKET&source=RESOLUTION&status=RESOLVED&priority=P2' +
      `&categoryId=${SUBCATEGORY_VPN}&tagId=${TAG_VIP}&includeArchived=true&sort=occurredAt%2Cdesc`;
    expect(currentUrl(router)).toBe(`/search?${filters}`);
    await waitFor(() => expect(String(seen.at(-1))).toBe(`${filters}&page=0&size=20`));

    await user.click(screen.getByRole('checkbox', { name: 'Tickets' }));
    expect(router.state.location.search).not.toContain('source=TICKET');

    await user.click(screen.getByRole('button', { name: 'Clear filters' }));
    expect(currentUrl(router)).toBe('/search?q=vpn&sort=occurredAt%2Cdesc');
    expect(screen.queryByRole('button', { name: 'Clear filters' })).not.toBeInTheDocument();
  });

  it('takes complete days only and says when the range is reversed', async () => {
    const seen = serve(searchHitsFixture());
    const { router } = renderApp('/search?q=vpn&to=2026-12-15');
    await screen.findByRole('list', { name: 'Results' });
    const from = screen.getByLabelText('From');

    // A year being typed stays in the box and changes nothing yet.
    fireEvent.change(from, { target: { value: '0020-12-20' } });
    expect(from).toHaveValue('0020-12-20');
    expect(currentUrl(router)).toBe('/search?q=vpn&to=2026-12-15');

    fireEvent.change(from, { target: { value: '2026-12-20' } });
    expect(await screen.findByRole('alert')).toHaveTextContent('The first day is after the last');
    expect(from).toBeInvalid();
    expect(screen.queryByRole('list', { name: 'Results' })).not.toBeInTheDocument();
    expect(seen).toHaveLength(1);

    fireEvent.change(from, { target: { value: '2026-12-10' } });
    expect(await screen.findByRole('list', { name: 'Results' })).toBeInTheDocument();
    await waitFor(() => expect(seen).toHaveLength(2));
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
    fireEvent.change(from, { target: { value: '' } });
    await waitFor(() => expect(currentUrl(router)).toBe('/search?q=vpn&to=2026-12-15'));
  });

  it('gives tips that fit a search without results, and a way out of the filters', async () => {
    const user = userEvent.setup();
    serve([]);
    const { router } = renderApp('/search?q=%22vpn+down%22&status=NEW');
    expect(await screen.findByText('Nothing found')).toBeInTheDocument();
    expect(screen.getByText('0 results')).toBeInTheDocument();
    const tips = screen.getByRole('list', { name: 'Search tips' });
    expect(tips).toHaveTextContent('Articles have no ticket status or priority');
    expect(tips).toHaveTextContent('Remove the quotes');
    expect(tips).toHaveTextContent('Use fewer words');
    expect(tips).toHaveTextContent('Include archived');

    await user.click(screen.getByRole('button', { name: 'Search without filters' }));
    await waitFor(() => expect(currentUrl(router)).toBe('/search?q=%22vpn+down%22'));
    await waitFor(() => expect(screen.getByText('0 results')).toBeInTheDocument());
    expect(screen.queryByText(/Articles have no ticket status/)).not.toBeInTheDocument();
    expect(
      screen.queryByRole('button', { name: 'Search without filters' }),
    ).not.toBeInTheDocument();
  });

  it('says so when there are only words to leave out', async () => {
    serve([]);
    renderApp('/search?q=-wifi');
    expect(await screen.findByText(/Type at least one word to look for/)).toBeInTheDocument();
    expect(screen.queryByText(/Use fewer words/)).not.toBeInTheDocument();
  });

  it('pages through the results and leads back from a page past the end', async () => {
    const user = userEvent.setup();
    serve(searchHitsFixture(), 45);
    const { router } = renderApp('/search?q=vpn');
    await screen.findByText('Page 1 of 3');
    expect(screen.getByText('45 results')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Previous' })).toBeDisabled();
    await user.click(screen.getByRole('button', { name: 'Next' }));
    await screen.findByText('Page 2 of 3');
    expect(currentUrl(router)).toBe('/search?q=vpn&page=2');

    serve([], 45);
    await router.navigate('/search?q=vpn&page=9');
    expect(await screen.findByText('Nothing on this page')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Previous' }));
    await waitFor(() => expect(currentUrl(router)).toBe('/search?q=vpn&page=3'));
  });

  it('keeps the last results, marked as old, while the next search loads', async () => {
    const user = userEvent.setup();
    serve(searchHitsFixture());
    renderApp('/search?q=vpn');
    await screen.findByText('4 results');
    server.use(
      rest.get(api('/search'), async () => {
        await delay(100);
        return HttpResponse.json(pageOf(searchHitsFixture().slice(0, 1)));
      }),
    );
    await user.clear(searchBox());
    await user.type(searchBox(), 'drops{Enter}');
    expect(await screen.findByText('Searching…')).toBeInTheDocument();
    expect(screen.getByRole('list', { name: 'Results' }).parentElement).toHaveAttribute(
      'aria-busy',
      'true',
    );
    expect(await screen.findByText('1 result')).toBeInTheDocument();
  });

  it('follows the search of the top bar', async () => {
    const user = userEvent.setup();
    const seen = serve(searchHitsFixture());
    renderApp('/search?q=vpn');
    await screen.findByRole('list', { name: 'Results' });
    await user.type(screen.getByRole('searchbox', { name: 'Search tickets' }), 'printer{Enter}');
    await waitFor(() => expect(searchBox()).toHaveValue('printer'));
    await waitFor(() => expect(seen.at(-1)?.get('q')).toBe('printer'));
  });

  it('shows the API error and retries', async () => {
    const user = userEvent.setup();
    server.use(rest.get(api('/search'), () => problem(400, 'The search is not valid.')));
    renderApp('/search?q=vpn');
    const alert = await screen.findByRole('alert');
    expect(alert).toHaveTextContent('The search is not valid.');
    serve(searchHitsFixture());
    await user.click(within(alert).getByRole('button', { name: 'Try again' }));
    expect(await screen.findByRole('list', { name: 'Results' })).toBeInTheDocument();
  });

  it.each(THEMES)('has no axe violations in the %s theme', async (theme) => {
    document.documentElement.dataset.theme = theme;
    serve(searchHitsFixture());
    const { router } = renderApp('/search?q=vpn&status=RESOLVED');
    await screen.findByRole('list', { name: 'Results' });
    expect(await axeViolations(document.body)).toEqual([]);

    serve([]);
    await router.navigate('/search?q=nothing&from=2026-12-15');
    await screen.findByText('Nothing found');
    expect(await axeViolations(document.body)).toEqual([]);
  });
});
