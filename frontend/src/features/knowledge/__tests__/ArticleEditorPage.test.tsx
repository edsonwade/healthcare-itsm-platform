import { act, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http as rest, HttpResponse } from 'msw';
import { afterEach, beforeAll, describe, expect, it, vi } from 'vitest';
import { clearAccessToken } from '@/lib/auth/tokenStore';
import { axeViolations, THEMES } from '@/test/a11y';
import { signedInHandlers, testUser } from '@/test/msw/authHandlers';
import { ARTICLE_ID, articleFixture } from '@/test/msw/knowledgeHandlers';
import { api, server } from '@/test/msw/server';
import {
  CATEGORY_HARDWARE,
  CATEGORY_NETWORK,
  problem,
  TAG_URGENT,
  TAG_VIP,
  TICKET_ID,
  TICKET_ID_2,
} from '@/test/msw/ticketHandlers';
import { currentUrl, renderApp } from '@/test/renderApp';
import type { Article } from '../types';

const NEW = '/knowledge/new';
const EDIT = `/knowledge/${ARTICLE_ID}/edit`;

/** Serves `article` and accepts saves; returns the bodies received. */
function serve(article: Article = articleFixture()): unknown[] {
  const saved: unknown[] = [];
  const save = async ({ request }: { request: Request }) => {
    saved.push(await request.json());
    return HttpResponse.json(article);
  };
  server.use(
    rest.get(api('/knowledge-articles/:id'), () => HttpResponse.json(article)),
    rest.post(api('/knowledge-articles'), save),
    rest.put(api('/knowledge-articles/:id'), save),
  );
  return saved;
}

const field = (name: string) => screen.findByRole('textbox', { name });

describe('ArticleEditorPage', () => {
  beforeAll(async () => {
    await Promise.all([import('../pages/ArticleEditorPage'), import('../pages/ArticleDetailPage')]);
  });

  afterEach(() => {
    vi.useRealTimers();
    clearAccessToken();
    delete document.documentElement.dataset.theme;
  });

  it('creates a draft with category, tags and a related ticket', async () => {
    const user = userEvent.setup();
    const saved = serve();
    const { router } = renderApp(NEW);
    await user.type(await field('Title'), 'Printer spooler');
    await user.type(await field('Solution'), 'Restart it.');
    await user.selectOptions(screen.getByRole('combobox', { name: 'Category' }), 'Hardware');
    await user.click(screen.getByRole('checkbox', { name: 'vip' }));

    // Enter in the ticket search must search, not save the article.
    await user.type(
      screen.getByRole('searchbox', { name: 'Ticket reference or subject' }),
      'printer{Enter}',
    );
    const add = await screen.findByRole('button', { name: 'Add EV-1002' });
    expect(saved).toEqual([]);
    await user.click(add);
    expect(add).toBeDisabled();
    await user.click(screen.getByRole('button', { name: 'Add EV-1001' }));
    await user.click(screen.getByRole('button', { name: 'Remove EV-1001' }));

    await user.click(screen.getByRole('button', { name: 'Save draft' }));
    await waitFor(() => expect(currentUrl(router)).toBe(`/knowledge/${ARTICLE_ID}`));
    expect(saved).toEqual([
      {
        title: 'Printer spooler',
        summary: null,
        problem: null,
        symptoms: null,
        rootCause: null,
        technicalEnvironment: null,
        troubleshootingSteps: null,
        solution: 'Restart it.',
        workaround: null,
        categoryId: CATEGORY_HARDWARE,
        tagIds: [TAG_VIP],
        relatedTicketIds: [TICKET_ID_2],
      },
    ]);
  });

  it('requires a title before sending', async () => {
    const user = userEvent.setup();
    const saved = serve();
    renderApp(NEW);
    await user.click(await screen.findByRole('button', { name: 'Save draft' }));
    expect(await screen.findByText('Enter a title.')).toBeInTheDocument();
    expect(await field('Title')).toHaveFocus();
    expect(saved).toEqual([]);
  });

  it('previews the markdown of a section, sanitized, while typing', async () => {
    const user = userEvent.setup();
    serve();
    renderApp(NEW);
    const toggle = await screen.findByRole('button', { name: 'Preview problem' });
    expect(toggle).toHaveAttribute('aria-expanded', 'false');
    await user.click(toggle);
    const preview = screen.getByRole('region', { name: 'Problem preview' });
    expect(preview).toHaveTextContent('Nothing to preview.');
    await user.type(await field('Problem'), '**Down** <img src=x>');
    expect(within(preview).getByText('Down').tagName).toBe('STRONG');
    expect(preview).toHaveTextContent('Down <img src=x>');
    expect(preview.querySelector('img')).toBeNull();
    await user.click(toggle);
    expect(screen.queryByRole('region', { name: 'Problem preview' })).not.toBeInTheDocument();
  });

  it('edits with the version read, keeping the source ticket', async () => {
    const user = userEvent.setup();
    const saved = serve();
    const { router } = renderApp(EDIT);
    expect(await field('Title')).toHaveValue('VPN drops every hour');
    expect(screen.getByRole('combobox', { name: 'Category' })).toHaveDisplayValue('Network');
    expect(screen.getByRole('checkbox', { name: 'urgent' })).toBeChecked();
    expect(screen.getByText('Source ticket')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Remove EV-1001' })).not.toBeInTheDocument();

    await user.type(await field('Symptoms'), 'It drops.');
    await user.click(screen.getByRole('button', { name: 'Save changes' }));
    await waitFor(() => expect(currentUrl(router)).toBe(`/knowledge/${ARTICLE_ID}`));
    expect(saved).toEqual([
      expect.objectContaining({
        symptoms: 'It drops.',
        rootCause: 'Rekey interval **too short**.',
        categoryId: CATEGORY_NETWORK,
        tagIds: [TAG_URGENT],
        relatedTicketIds: [TICKET_ID],
        version: 4,
      }),
    ]);
  });

  it('keeps the text on a conflict until the user reloads', async () => {
    const user = userEvent.setup();
    serve();
    renderApp(EDIT);
    const solution = await field('Solution');
    await user.clear(solution);
    await user.type(solution, 'My text');

    const theirs = articleFixture({ solution: 'Their text', version: 5 });
    const saved = serve(theirs);
    let reads = 0;
    server.use(
      rest.get(api('/knowledge-articles/:id'), () => {
        reads += 1;
        return HttpResponse.json(theirs);
      }),
      rest.put(api('/knowledge-articles/:id'), () =>
        problem(409, 'The article was changed by someone else. Reload it and try again.'),
      ),
    );
    // Coming back to the window after a while reads the article again; the text must survive.
    vi.useFakeTimers({ toFake: ['Date'], now: Date.now() + 60_000 });
    act(() => {
      window.dispatchEvent(new Event('visibilitychange'));
    });
    await waitFor(() => expect(reads).toBe(1));
    await user.click(screen.getByRole('button', { name: 'Save changes' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('changed by someone else');
    expect(await field('Solution')).toHaveValue('My text');

    await user.click(screen.getByRole('button', { name: 'Discard my changes and reload' }));
    await waitFor(async () => expect(await field('Solution')).toHaveValue('Their text'));
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();

    server.use(
      rest.put(api('/knowledge-articles/:id'), async ({ request }) => {
        saved.push(await request.json());
        return HttpResponse.json(articleFixture({ version: 6 }));
      }),
    );
    await user.click(screen.getByRole('button', { name: 'Save changes' }));
    await waitFor(() => expect(saved).toEqual([expect.objectContaining({ version: 5 })]));
  });

  it('puts server errors on their fields', async () => {
    const user = userEvent.setup();
    serve();
    server.use(
      rest.put(api('/knowledge-articles/:id'), () =>
        problem(400, 'Validation failed.', [{ field: 'summary', message: 'Too long.' }]),
      ),
    );
    renderApp(EDIT);
    await user.click(await screen.findByRole('button', { name: 'Save changes' }));
    expect(await screen.findByText('Too long.')).toBeInTheDocument();
    expect(await field('Summary')).toHaveAttribute('aria-invalid', 'true');

    server.use(
      rest.put(api('/knowledge-articles/:id'), () =>
        problem(422, 'One or more related tickets do not exist.'),
      ),
    );
    await user.click(screen.getByRole('button', { name: 'Save changes' }));
    await waitFor(() =>
      expect(screen.getByRole('alert')).toHaveTextContent(
        'One or more related tickets do not exist.',
      ),
    );
  });

  it('does not edit an archived article, nor for a read-only role', async () => {
    serve(articleFixture({ status: 'ARCHIVED' }));
    const { unmount } = renderApp(EDIT);
    expect(await screen.findByText(/Archived articles cannot be edited/)).toBeInTheDocument();
    expect(screen.queryByRole('form')).not.toBeInTheDocument();
    unmount();

    server.use(...signedInHandlers({ ...testUser, role: 'VIEWER' }));
    renderApp(NEW);
    expect(await screen.findByText(/Your role is read-only/)).toBeInTheDocument();
    expect(screen.queryByRole('form')).not.toBeInTheDocument();
  });

  it('shows load errors of the article and of the catalog', async () => {
    server.use(rest.get(api('/knowledge-articles/:id'), () => problem(404, 'No such article.')));
    const { unmount } = renderApp(EDIT);
    expect(await screen.findByText('Article not found')).toBeInTheDocument();
    unmount();

    const user = userEvent.setup();
    let calls = 0;
    server.use(
      rest.get(api('/tags'), () => {
        calls += 1;
        return calls === 1 ? problem(400, 'No tags today.') : HttpResponse.json([]);
      }),
    );
    renderApp(NEW);
    expect(await screen.findByText('No tags today.')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Try again' }));
    expect(await field('Title')).toBeInTheDocument();
  });

  it.each(THEMES)('has no axe violations in the %s theme', async (theme) => {
    document.documentElement.dataset.theme = theme;
    serve();
    renderApp(EDIT);
    await field('Title');
    await userEvent.click(screen.getByRole('button', { name: 'Preview root cause' }));
    expect(await axeViolations(document.body)).toEqual([]);
  });
});
