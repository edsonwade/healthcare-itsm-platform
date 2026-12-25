import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http as rest, HttpResponse } from 'msw';
import { afterEach, beforeAll, describe, expect, it } from 'vitest';
import type { TicketStatus } from '@/components/common';
import { clearAccessToken } from '@/lib/auth/tokenStore';
import { axeViolations, THEMES } from '@/test/a11y';
import { signedInHandlers, testUser } from '@/test/msw/authHandlers';
import { ARTICLE_ID, articleFixture } from '@/test/msw/knowledgeHandlers';
import { api, server } from '@/test/msw/server';
import { commentsFixture, problem, ticketFixture, TICKET_ID } from '@/test/msw/ticketHandlers';
import { currentUrl, renderApp } from '@/test/renderApp';

const detailPath = `/tickets/${TICKET_ID}`;

describe('TicketDetailPage', () => {
  beforeAll(async () => {
    await import('../pages/TicketDetailPage');
  });

  afterEach(() => {
    clearAccessToken();
    delete document.documentElement.dataset.theme;
  });

  it('shows the header and the overview', async () => {
    renderApp(detailPath);
    expect(
      await screen.findByRole('heading', { level: 1, name: 'VPN drops every hour' }),
    ).toBeInTheDocument();
    expect(screen.getByText('EV-1001')).toHaveClass('font-mono');
    expect(screen.getByText('High')).toBeInTheDocument();
    expect(screen.getByText('In progress')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Edit' })).toHaveAttribute(
      'href',
      `${detailPath}/edit`,
    );

    const panel = screen.getByRole('tabpanel', { name: 'Overview' });
    expect(within(panel).getByText('Ana Costa')).toBeInTheDocument();
    expect(await within(panel).findByText('Network / VPN')).toBeInTheDocument();
    expect(await within(panel).findByText('urgent')).toBeInTheDocument();
    expect(within(panel).getByText('15 Dec 2026, 09:30')).toBeInTheDocument();
    expect(within(panel).getByText('The VPN client disconnects.')).toBeInTheDocument();
    expect(within(panel).getByText('ERR_TUNNEL_CLOSED')).toBeInTheDocument();
  });

  it('switches tabs with the keyboard and keeps the tab in the URL', async () => {
    const user = userEvent.setup();
    const { router } = renderApp(detailPath);
    const overview = await screen.findByRole('tab', { name: 'Overview' });
    expect(overview).toHaveAttribute('aria-selected', 'true');

    overview.focus();
    await user.keyboard('{ArrowRight}');
    const history = screen.getByRole('tab', { name: 'Status history' });
    expect(history).toHaveFocus();
    expect(history).toHaveAttribute('aria-selected', 'true');
    await waitFor(() => expect(currentUrl(router)).toBe(`${detailPath}?tab=history`));

    await user.keyboard('{End}');
    expect(screen.getByRole('tab', { name: 'Attachments' })).toHaveFocus();
    await user.keyboard('{ArrowRight}');
    expect(screen.getByRole('tab', { name: 'Overview' })).toHaveFocus();
    await waitFor(() => expect(currentUrl(router)).toBe(detailPath));
  });

  it('lists the status history, registration first', async () => {
    renderApp(`${detailPath}?tab=history`);
    const list = await screen.findByRole('list', { name: 'Status history' });
    const items = within(list).getAllByRole('listitem');
    expect(items).toHaveLength(2);
    expect(within(items[0] as HTMLElement).getByText('Registered as')).toBeInTheDocument();
    expect(
      within(items[1] as HTMLElement).getByText('Started the investigation.'),
    ).toBeInTheDocument();
  });

  it('shows the history error with a retry', async () => {
    const user = userEvent.setup();
    let calls = 0;
    server.use(
      rest.get(api(`/tickets/${TICKET_ID}/status-history`), () => {
        calls += 1;
        return calls === 1 ? problem(403, 'Not allowed.') : HttpResponse.json([]);
      }),
    );
    renderApp(`${detailPath}?tab=history`);
    const alert = await screen.findByRole('alert');
    expect(alert).toHaveTextContent('Not allowed.');
    await user.click(within(alert).getByRole('button', { name: 'Try again' }));
    expect(await screen.findByText('No status changes yet')).toBeInTheDocument();
  });

  it('lists comments and adds one', async () => {
    const user = userEvent.setup();
    const comments = commentsFixture();
    const bodies: unknown[] = [];
    server.use(
      rest.get(api(`/tickets/${TICKET_ID}/comments`), () => HttpResponse.json(comments)),
      rest.post(api(`/tickets/${TICKET_ID}/comments`), async ({ request }) => {
        const body = (await request.json()) as { body: string };
        bodies.push(body);
        comments.push({
          id: '00000000-0000-4000-8000-0000000000d2',
          body: body.body,
          createdAt: '2026-12-15T11:00:00Z',
          createdBy: 'owner',
          updatedAt: '2026-12-15T11:00:00Z',
          updatedBy: 'owner',
          version: 0,
        });
        return HttpResponse.json(comments.at(-1), { status: 201 });
      }),
    );
    renderApp(`${detailPath}?tab=comments`);
    expect(await screen.findByText('Asked the user for the client logs.')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Add comment' }));
    expect(screen.getByRole('textbox', { name: 'New comment' })).toHaveAccessibleDescription(
      'Write a comment first.',
    );

    await user.type(screen.getByRole('textbox', { name: 'New comment' }), 'Logs received.');
    await user.click(screen.getByRole('button', { name: 'Add comment' }));
    expect(await screen.findByText('Logs received.')).toBeInTheDocument();
    expect(bodies).toEqual([{ body: 'Logs received.' }]);
    expect(screen.getByRole('textbox', { name: 'New comment' })).toHaveValue('');
  });

  it('shows the server message when a comment is refused', async () => {
    const user = userEvent.setup();
    server.use(
      rest.post(api(`/tickets/${TICKET_ID}/comments`), () =>
        problem(400, 'Invalid request content.', [
          { field: 'body', message: 'size must be at most 10000' },
        ]),
      ),
    );
    renderApp(`${detailPath}?tab=comments`);
    await user.type(await screen.findByRole('textbox', { name: 'New comment' }), 'x');
    await user.click(screen.getByRole('button', { name: 'Add comment' }));
    await waitFor(() =>
      expect(screen.getByRole('textbox', { name: 'New comment' })).toHaveAccessibleDescription(
        'size must be at most 10000',
      ),
    );
  });

  it('shows an empty comments state', async () => {
    server.use(rest.get(api(`/tickets/${TICKET_ID}/comments`), () => HttpResponse.json([])));
    renderApp(`${detailPath}?tab=comments`);
    expect(await screen.findByText('No comments yet')).toBeInTheDocument();
  });

  it('lists the attachments with size and uploader', async () => {
    renderApp(`${detailPath}?tab=attachments`);
    const list = await screen.findByRole('list', { name: 'Attachments' });
    expect(within(list).getByText('vpn-client.log')).toBeInTheDocument();
    expect(within(list).getByText(/2\.0 KB · owner/)).toBeInTheDocument();
  });

  it('shows an empty attachments state', async () => {
    server.use(rest.get(api(`/tickets/${TICKET_ID}/attachments`), () => HttpResponse.json([])));
    renderApp(`${detailPath}?tab=attachments`);
    expect(await screen.findByText('No attachments')).toBeInTheDocument();
  });

  it('toggles the favorite', async () => {
    const user = userEvent.setup();
    let favorite = false;
    server.use(
      rest.get(api(`/tickets/${TICKET_ID}`), () => HttpResponse.json(ticketFixture({ favorite }))),
      rest.put(api(`/tickets/${TICKET_ID}/favorite`), () => {
        favorite = true;
        return new HttpResponse(null, { status: 204 });
      }),
    );
    renderApp(detailPath);
    await user.click(await screen.findByRole('button', { name: 'Add EV-1001 to favorites' }));
    expect(
      await screen.findByRole('button', { name: 'Remove EV-1001 from favorites' }),
    ).toHaveAttribute('aria-pressed', 'true');
  });

  it('is read-only for a viewer', async () => {
    server.use(...signedInHandlers({ ...testUser, role: 'VIEWER' }));
    renderApp(`${detailPath}?tab=comments`);
    await screen.findByText('Asked the user for the client logs.');
    expect(screen.queryByRole('link', { name: 'Edit' })).not.toBeInTheDocument();
    expect(screen.queryByRole('textbox', { name: 'New comment' })).not.toBeInTheDocument();
  });

  it('offers no edit or new comment on an archived ticket', async () => {
    server.use(
      rest.get(api(`/tickets/${TICKET_ID}`), () =>
        HttpResponse.json(ticketFixture({ status: 'ARCHIVED' })),
      ),
    );
    renderApp(`${detailPath}?tab=comments`);
    await screen.findByText('Asked the user for the client logs.');
    expect(screen.getByText('Archived')).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Edit' })).not.toBeInTheDocument();
    expect(screen.queryByRole('textbox', { name: 'New comment' })).not.toBeInTheDocument();
  });

  describe('create article', () => {
    /** Serves the ticket with a status that the test can change. */
    function serveTicket(status: TicketStatus) {
      const ticket = { status };
      server.use(
        rest.get(api(`/tickets/${TICKET_ID}`), () => HttpResponse.json(ticketFixture(ticket))),
      );
      return ticket;
    }

    it('turns a resolved ticket into a draft and opens it in the editor', async () => {
      const user = userEvent.setup();
      serveTicket('RESOLVED');
      let created = 0;
      server.use(
        rest.post(api(`/tickets/${TICKET_ID}/knowledge-articles`), () => {
          created += 1;
          return HttpResponse.json(articleFixture(), { status: 201 });
        }),
      );
      const { router } = renderApp(detailPath);
      await user.click(await screen.findByRole('button', { name: 'Create article' }));
      expect(await screen.findByRole('textbox', { name: 'Solution' })).toHaveValue(
        'New gateway profile.',
      );
      expect(currentUrl(router)).toBe(`/knowledge/${ARTICLE_ID}/edit`);
      expect(created).toBe(1);
    });

    it('says why the server refused, and shows the ticket as it is now', async () => {
      const user = userEvent.setup();
      const ticket = serveTicket('RESOLVED');
      server.use(
        rest.post(api(`/tickets/${TICKET_ID}/knowledge-articles`), () =>
          problem(409, 'Only a resolved ticket can be turned into an article.'),
        ),
      );
      renderApp(detailPath);
      const button = await screen.findByRole('button', { name: 'Create article' });
      ticket.status = 'REOPENED';
      await user.click(button);
      expect(await screen.findByRole('alert')).toHaveTextContent(
        'Only a resolved ticket can be turned into an article.',
      );
      expect(await screen.findByText('Reopened', { selector: 'span' })).toBeInTheDocument();
      expect(screen.queryByRole('button', { name: 'Create article' })).not.toBeInTheDocument();
    });

    it('is not offered on an open ticket, nor to a viewer', async () => {
      const { unmount } = renderApp(detailPath);
      await screen.findByRole('link', { name: 'Edit' });
      expect(screen.queryByRole('button', { name: 'Create article' })).not.toBeInTheDocument();
      unmount();

      serveTicket('RESOLVED');
      server.use(...signedInHandlers({ ...testUser, role: 'VIEWER' }));
      renderApp(detailPath);
      await screen.findByRole('heading', { level: 1, name: 'VPN drops every hour' });
      expect(screen.queryByRole('button', { name: 'Create article' })).not.toBeInTheDocument();
    });
  });

  it('shows not found for an unknown ticket, with the way back', async () => {
    renderApp('/tickets/00000000-0000-4000-8000-000000000999');
    expect(await screen.findByText('Ticket not found')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Try again' })).not.toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'All tickets' })).toHaveAttribute('href', '/tickets');
  });

  it('shows a loading skeleton first', async () => {
    renderApp(detailPath);
    expect(await screen.findByText('Loading ticket…')).toBeInTheDocument();
    await screen.findByRole('heading', { level: 1, name: 'VPN drops every hour' });
  });

  it.each(THEMES)('has no axe violations in the %s theme', async (theme) => {
    document.documentElement.dataset.theme = theme;
    renderApp(`${detailPath}?tab=comments`);
    await screen.findByText('Asked the user for the client logs.');
    expect(await axeViolations(document.body)).toEqual([]);
  });
});
