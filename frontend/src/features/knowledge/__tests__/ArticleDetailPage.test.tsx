import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http as rest, HttpResponse } from 'msw';
import { afterEach, beforeAll, describe, expect, it } from 'vitest';
import { clearAccessToken } from '@/lib/auth/tokenStore';
import { axeViolations, THEMES } from '@/test/a11y';
import { signedInHandlers, testUser } from '@/test/msw/authHandlers';
import { ARTICLE_ID, articleFixture } from '@/test/msw/knowledgeHandlers';
import { api, server } from '@/test/msw/server';
import { problem, TICKET_ID } from '@/test/msw/ticketHandlers';
import { renderApp } from '@/test/renderApp';
import type { Article } from '../types';

const PATH = `/knowledge/${ARTICLE_ID}`;

/** One article on the server; the status actions change it. Returns the actions received. */
function serve(initial: Article) {
  let article = initial;
  const actions: { action: string; version: unknown }[] = [];
  server.use(
    rest.get(api('/knowledge-articles/:id'), () => HttpResponse.json(article)),
    rest.post(api('/knowledge-articles/:id/:action'), async ({ params, request }) => {
      const { version } = (await request.json()) as { version: unknown };
      const action = String(params.action);
      actions.push({ action, version });
      const status =
        action === 'publish' ? 'PUBLISHED' : action === 'archive' ? 'ARCHIVED' : 'DRAFT';
      article = { ...article, status, version: article.version + 1 };
      return HttpResponse.json(article);
    }),
  );
  return { actions, replace: (next: Article) => (article = next) };
}

const heading = () => screen.findByRole('heading', { level: 1, name: 'VPN drops every hour' });

describe('ArticleDetailPage', () => {
  beforeAll(async () => {
    await import('../pages/ArticleDetailPage');
  });

  afterEach(() => {
    clearAccessToken();
    delete document.documentElement.dataset.theme;
  });

  it('shows the filled sections with their markdown, and the facts', async () => {
    serve(articleFixture());
    renderApp(PATH);
    await heading();
    expect(
      screen.getAllByRole('heading', { level: 2 }).map((element) => element.textContent),
    ).toEqual(['Problem', 'Root cause', 'Troubleshooting steps', 'Solution', 'Related tickets']);
    expect(screen.getByText('too short').tagName).toBe('STRONG');
    expect(
      within(screen.getByRole('region', { name: 'Troubleshooting steps' })).getAllByRole(
        'listitem',
      ),
    ).toHaveLength(2);
    expect(
      screen.getByText('Still empty: Symptoms, Technical environment, Workaround.'),
    ).toBeInTheDocument();

    const facts = within(screen.getByRole('complementary', { name: 'About this article' }));
    expect(await facts.findByText('Network')).toBeInTheDocument();
    expect(await facts.findByText('urgent')).toBeInTheDocument();
    expect(facts.getByText('Not yet')).toBeInTheDocument();
    expect(facts.getByRole('link', { name: 'EV-1001' })).toHaveAttribute(
      'href',
      `/tickets/${TICKET_ID}`,
    );
    expect(facts.getByText('This article was created from it')).toBeInTheDocument();
  });

  it('renders hostile article text as text', async () => {
    serve(articleFixture({ solution: '<img src=x onerror=alert(1)> [go](javascript:alert)' }));
    renderApp(PATH);
    const solution = await screen.findByRole('region', { name: 'Solution' });
    expect(solution).toHaveTextContent('<img src=x onerror=alert(1)> [go](javascript:alert)');
    expect(solution.querySelector('img, a')).toBeNull();
  });

  it('publishes a draft with the version on screen', async () => {
    const user = userEvent.setup();
    const { actions } = serve(articleFixture());
    renderApp(PATH);
    await user.click(await screen.findByRole('button', { name: 'Publish' }));
    expect(await screen.findByText('Published', { selector: 'span' })).toBeInTheDocument();
    expect(actions).toEqual([{ action: 'publish', version: 4 }]);
    expect(screen.queryByRole('button', { name: 'Publish' })).not.toBeInTheDocument();
    await waitFor(async () => expect(await heading()).toHaveFocus());
  });

  it('archives after a confirmation, and restores', async () => {
    const user = userEvent.setup();
    const { actions } = serve(articleFixture());
    renderApp(PATH);
    await user.click(await screen.findByRole('button', { name: 'Archive' }));
    let dialog = await screen.findByRole('dialog', { name: 'Archive this article?' });
    await user.click(within(dialog).getByRole('button', { name: 'Cancel' }));
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(actions).toEqual([]);

    await user.click(screen.getByRole('button', { name: 'Archive' }));
    dialog = await screen.findByRole('dialog');
    await user.click(within(dialog).getByRole('button', { name: 'Archive article' }));
    await user.click(await screen.findByRole('button', { name: 'Restore' }));
    expect(await screen.findByRole('link', { name: 'Edit' })).toBeInTheDocument();
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(actions).toEqual([
      { action: 'archive', version: 4 },
      { action: 'unarchive', version: 5 },
    ]);
  });

  it('shows the current article when it had changed meanwhile', async () => {
    const user = userEvent.setup();
    const { replace } = serve(articleFixture());
    renderApp(PATH);
    const publish = await screen.findByRole('button', { name: 'Publish' });
    replace(articleFixture({ solution: 'Another solution.', version: 5 }));
    server.use(rest.post(api('/knowledge-articles/:id/publish'), () => problem(409, 'Reload it.')));
    await user.click(publish);
    expect(await screen.findByRole('alert')).toHaveTextContent('so nothing was done');
    expect(screen.getByText('Another solution.')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Publish' })).toBeEnabled();
  });

  it('only shows the article to a read-only role', async () => {
    server.use(...signedInHandlers({ ...testUser, role: 'VIEWER' }));
    serve(articleFixture());
    renderApp(PATH);
    await heading();
    for (const name of ['Publish', 'Archive']) {
      expect(screen.queryByRole('button', { name })).not.toBeInTheDocument();
    }
    expect(screen.queryByRole('link', { name: 'Edit' })).not.toBeInTheDocument();
    expect(screen.queryByText(/Still empty/)).not.toBeInTheDocument();
  });

  it('says when there is no such article, and retries other errors', async () => {
    const user = userEvent.setup();
    server.use(rest.get(api('/knowledge-articles/:id'), () => problem(404, 'Not found.')));
    const { unmount } = renderApp(PATH);
    expect(await screen.findByText('Article not found')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Try again' })).not.toBeInTheDocument();
    unmount();

    server.use(rest.get(api('/knowledge-articles/:id'), () => problem(400, 'Bad id.')));
    renderApp(PATH);
    expect(await screen.findByText('Bad id.')).toBeInTheDocument();
    serve(articleFixture());
    await user.click(screen.getByRole('button', { name: 'Try again' }));
    expect(await heading()).toBeInTheDocument();
  });

  it.each(THEMES)('has no axe violations in the %s theme', async (theme) => {
    document.documentElement.dataset.theme = theme;
    serve(articleFixture());
    renderApp(PATH);
    await heading();
    expect(await axeViolations(document.body)).toEqual([]);
  });
});
