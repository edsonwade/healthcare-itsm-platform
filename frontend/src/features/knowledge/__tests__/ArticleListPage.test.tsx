import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http as rest, HttpResponse } from 'msw';
import { afterEach, beforeAll, describe, expect, it } from 'vitest';
import { clearAccessToken } from '@/lib/auth/tokenStore';
import { axeViolations, THEMES } from '@/test/a11y';
import { signedInHandlers, testUser } from '@/test/msw/authHandlers';
import {
  ARTICLE_ID,
  ARTICLE_ID_2,
  articleFixture,
  articleSummaryOf,
} from '@/test/msw/knowledgeHandlers';
import { api, server } from '@/test/msw/server';
import {
  pageOf,
  problem,
  summaryOf,
  TAG_VIP,
  TICKET_ID,
  ticketFixture,
} from '@/test/msw/ticketHandlers';
import { currentUrl, renderApp } from '@/test/renderApp';
import type { ArticleSummary } from '../types';

const twoArticles = () => [
  articleSummaryOf(articleFixture()),
  articleSummaryOf(
    articleFixture({
      id: ARTICLE_ID_2,
      title: 'Printer spooler restart',
      summary: null,
      categoryId: null,
      tagIds: [],
      status: 'PUBLISHED',
    }),
  ),
];

/** Answers every list request with `articles` out of `total`; returns the query strings received. */
function serve(articles: ArticleSummary[], total = articles.length): string[] {
  const seen: string[] = [];
  server.use(
    rest.get(api('/knowledge-articles'), ({ request }) => {
      const url = new URL(request.url);
      seen.push(url.search);
      return HttpResponse.json(pageOf(articles, Number(url.searchParams.get('page')), 20, total));
    }),
  );
  return seen;
}

describe('ArticleListPage', () => {
  beforeAll(async () => {
    await Promise.all([
      import('../pages/ArticleListPage'),
      import('../pages/ArticleDetailPage'),
      import('../pages/ArticleEditorPage'),
    ]);
  });

  afterEach(() => {
    clearAccessToken();
    delete document.documentElement.dataset.theme;
  });

  it('lists articles with status, summary, category, tags and last change', async () => {
    const seen = serve(twoArticles());
    renderApp('/knowledge');
    const list = await screen.findByRole('list', { name: 'Articles' });
    const [first, second] = within(list).getAllByRole('listitem') as [HTMLElement, HTMLElement];

    expect(within(first).getByRole('link', { name: 'VPN drops every hour' })).toHaveAttribute(
      'href',
      `/knowledge/${ARTICLE_ID}`,
    );
    expect(within(first).getByText('Draft')).toBeInTheDocument();
    expect(within(first).getByText('Raised the rekey timer.')).toBeInTheDocument();
    await waitFor(() =>
      expect(first).toHaveTextContent('Network · urgent · Updated 16 Dec 2026, 10:30 by owner'),
    );
    expect(within(second).getByText('Published')).toBeInTheDocument();
    expect(screen.getByText(/Page 1 of 1 · 2 articles/)).toBeInTheDocument();
    expect(seen).toEqual(['?page=0&size=20']);
  });

  it('searches and filters through the URL', async () => {
    const user = userEvent.setup();
    const seen = serve(twoArticles());
    const { router } = renderApp('/knowledge?page=2');
    await screen.findByRole('list', { name: 'Articles' });
    const sort = screen.getByRole('combobox', { name: 'Sort by' });
    expect(sort).toHaveDisplayValue('Last updated');

    await user.type(
      screen.getByRole('searchbox', { name: 'Search' }),
      '"rekey timer" -wifi{Enter}',
    );
    await waitFor(() => expect(currentUrl(router)).toBe('/knowledge?q=%22rekey+timer%22+-wifi'));
    await waitFor(() => expect(seen.at(-1)).toBe('?q=%22rekey+timer%22+-wifi&page=0&size=20'));
    expect(sort).toHaveDisplayValue('Most relevant');

    await user.selectOptions(screen.getByRole('combobox', { name: 'Status' }), 'Archived');
    await user.selectOptions(await screen.findByRole('combobox', { name: 'Tag' }), 'vip');
    await user.selectOptions(sort, 'Title');
    await waitFor(() => {
      const last = new URLSearchParams(seen.at(-1));
      expect(last.get('status')).toBe('ARCHIVED');
      expect(last.get('tagId')).toBe(TAG_VIP);
      expect(last.get('sort')).toBe('title,asc');
    });

    await user.click(screen.getByRole('button', { name: 'Clear filters' }));
    await waitFor(() => expect(currentUrl(router)).toBe('/knowledge?sort=title'));
    expect(screen.getByRole('searchbox', { name: 'Search' })).toHaveValue('');
  });

  it('pages through the results and leads back from a page past the end', async () => {
    const user = userEvent.setup();
    serve(twoArticles(), 45);
    const { router } = renderApp('/knowledge');
    await screen.findByText(/Page 1 of 3 · 45 articles/);
    await user.click(screen.getByRole('button', { name: 'Next' }));
    await screen.findByText(/Page 2 of 3/);
    expect(currentUrl(router)).toBe('/knowledge?page=2');

    serve([], 45);
    await router.navigate('/knowledge?page=9');
    expect(await screen.findByText('Nothing on this page')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Previous' }));
    await waitFor(() => expect(currentUrl(router)).toBe('/knowledge?page=3'));
  });

  it('tells an empty knowledge base from a search without results', async () => {
    const user = userEvent.setup();
    serve([]);
    const { router } = renderApp('/knowledge?q=nothing');
    expect(await screen.findByText('No articles match')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Clear search and filters' }));
    expect(await screen.findByText('No articles yet')).toBeInTheDocument();
    expect(currentUrl(router)).toBe('/knowledge');
  });

  it('shows the API error and retries', async () => {
    const user = userEvent.setup();
    server.use(
      rest.get(api('/knowledge-articles'), () => problem(400, 'The search is not valid.')),
    );
    renderApp('/knowledge');
    const alert = await screen.findByRole('alert');
    expect(alert).toHaveTextContent('The search is not valid.');
    serve(twoArticles());
    await user.click(within(alert).getByRole('button', { name: 'Try again' }));
    expect(await screen.findByRole('list', { name: 'Articles' })).toBeInTheDocument();
  });

  it('offers no writing to a read-only role', async () => {
    server.use(...signedInHandlers({ ...testUser, role: 'VIEWER' }));
    serve(twoArticles());
    renderApp('/knowledge');
    await screen.findByRole('list', { name: 'Articles' });
    expect(screen.queryByRole('link', { name: 'New article' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Create from ticket' })).not.toBeInTheDocument();
  });

  describe('create from ticket', () => {
    const resolved = () => summaryOf(ticketFixture({ status: 'RESOLVED' }));

    /** Records the ticket searches of the dialog. */
    function serveTickets(): URLSearchParams[] {
      const seen: URLSearchParams[] = [];
      server.use(
        rest.get(api('/tickets'), ({ request }) => {
          const params = new URL(request.url).searchParams;
          seen.push(params);
          return HttpResponse.json(pageOf(params.get('q') === 'none' ? [] : [resolved()]));
        }),
      );
      return seen;
    }

    async function openDialog(user: ReturnType<typeof userEvent.setup>) {
      await user.click(await screen.findByRole('button', { name: 'Create from ticket' }));
      return screen.findByRole('dialog', { name: 'Create from a ticket' });
    }

    it('lists resolved tickets and opens the filled-in draft in the editor', async () => {
      const user = userEvent.setup();
      serve([]);
      const seen = serveTickets();
      const created: string[] = [];
      server.use(
        rest.post(api('/tickets/:id/knowledge-articles'), ({ params }) => {
          created.push(String(params.id));
          return HttpResponse.json(articleFixture(), { status: 201 });
        }),
      );
      const { router } = renderApp('/knowledge');
      const dialog = await openDialog(user);
      await within(dialog).findByRole('button', { name: 'Use EV-1001' });
      expect(seen[0]?.getAll('status')).toEqual(['RESOLVED']);

      await user.type(within(dialog).getByRole('searchbox'), 'none{Enter}');
      expect(await within(dialog).findByText('No resolved ticket found.')).toBeInTheDocument();
      await user.clear(within(dialog).getByRole('searchbox'));
      await user.click(within(dialog).getByRole('button', { name: 'Find' }));
      await user.click(await within(dialog).findByRole('button', { name: 'Use EV-1001' }));

      await waitFor(() => expect(currentUrl(router)).toBe(`/knowledge/${ARTICLE_ID}/edit`));
      expect(created).toEqual([TICKET_ID]);
      expect(await screen.findByRole('textbox', { name: 'Root cause' })).toHaveValue(
        'Rekey interval **too short**.',
      );
      expect(screen.getByRole('textbox', { name: 'Solution' })).toHaveValue('New gateway profile.');
    });

    it('stays open with the reason when the server refuses', async () => {
      const user = userEvent.setup();
      serve([]);
      serveTickets();
      server.use(
        rest.post(api('/tickets/:id/knowledge-articles'), () =>
          problem(409, 'Only a resolved ticket can be turned into an article.'),
        ),
      );
      renderApp('/knowledge');
      const dialog = await openDialog(user);
      await user.click(await within(dialog).findByRole('button', { name: 'Use EV-1001' }));
      expect(await within(dialog).findByRole('alert')).toHaveTextContent(
        'Only a resolved ticket can be turned into an article.',
      );
      expect(await axeViolations(dialog)).toEqual([]);
      await user.click(within(dialog).getByRole('button', { name: 'Cancel' }));
      expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    });
  });

  it.each(THEMES)('has no axe violations in the %s theme', async (theme) => {
    document.documentElement.dataset.theme = theme;
    serve(twoArticles());
    renderApp('/knowledge');
    await screen.findByRole('list', { name: 'Articles' });
    expect(await axeViolations(document.body)).toEqual([]);
  });
});
