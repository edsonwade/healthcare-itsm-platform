import { fireEvent, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http as rest, HttpResponse } from 'msw';
import { afterEach, beforeAll, describe, expect, it } from 'vitest';
import { clearAccessToken } from '@/lib/auth/tokenStore';
import { axeViolations, THEMES } from '@/test/a11y';
import { signedInHandlers, testUser } from '@/test/msw/authHandlers';
import {
  closedCycleFixture,
  resolutionHandlers,
  resolutionState,
} from '@/test/msw/resolutionHandlers';
import { api, server } from '@/test/msw/server';
import { problem, ticketFixture, TICKET_ID } from '@/test/msw/ticketHandlers';
import { currentUrl, renderApp } from '@/test/renderApp';

const detailPath = `/tickets/${TICKET_ID}`;
const tabPath = `${detailPath}?tab=resolutions`;

function setup(state = resolutionState()) {
  server.use(...resolutionHandlers(state));
  return state;
}

const cycle = (number: number) => screen.findByRole('article', { name: `Cycle ${number}` });

async function openDialog(user: ReturnType<typeof userEvent.setup>) {
  await user.click(await screen.findByRole('button', { name: 'Resolve' }));
  return screen.getByRole('dialog', { name: 'Resolve EV-1001' });
}

describe('Resolutions on the ticket detail', () => {
  beforeAll(async () => {
    await import('@/features/tickets/pages/TicketDetailPage');
  });

  afterEach(() => {
    clearAccessToken();
    delete document.documentElement.dataset.theme;
  });

  it('shows the cycles in their own tab', async () => {
    setup(resolutionState([closedCycleFixture()]));
    renderApp(tabPath);
    expect(await screen.findByRole('tab', { name: 'Resolutions' })).toHaveAttribute(
      'aria-selected',
      'true',
    );
    expect(within(await cycle(1)).getByText('3h 05m')).toBeInTheDocument();
    expect(within(await cycle(1)).getByText('Resolved within SLA')).toBeInTheDocument();
  });

  it('resolves the ticket and shows the resolution it recorded', async () => {
    const user = userEvent.setup();
    const state = setup();
    const { router } = renderApp(detailPath);
    const dialog = await openDialog(user);
    const summary = within(dialog).getByRole('textbox', { name: 'Resolution summary' });
    expect(summary).toHaveFocus();

    await user.type(summary, '  Raised the timer.  ');
    await user.click(within(dialog).getByRole('button', { name: 'Resolve ticket' }));

    const closed = await cycle(1);
    expect(await within(closed).findByText('Raised the timer.')).toBeInTheDocument();
    expect(within(closed).getByText('Resolved within SLA')).toBeInTheDocument();
    expect(state.transitions).toEqual([
      { target: 'RESOLVED', reason: 'Raised the timer.', version: 3 },
    ]);
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Resolve' })).not.toBeInTheDocument();
    expect(screen.getByRole('heading', { level: 1 })).toHaveFocus();
    await waitFor(() => expect(currentUrl(router)).toBe(tabPath));
  });

  it('requires a summary, and sends the note only when there is one', async () => {
    const user = userEvent.setup();
    const state = setup();
    renderApp(detailPath);
    const dialog = await openDialog(user);
    const submit = within(dialog).getByRole('button', { name: 'Resolve ticket' });
    await user.click(submit);
    const summary = within(dialog).getByRole('textbox', { name: 'Resolution summary' });
    await waitFor(() => expect(summary).toHaveAccessibleDescription('This field is required.'));
    expect(state.transitions).toEqual([]);

    await user.type(summary, 'Fixed');
    await user.type(within(dialog).getByRole('textbox', { name: 'Note (optional)' }), 'By phone');
    await user.click(submit);
    await waitFor(() =>
      expect(state.transitions).toEqual([
        { target: 'RESOLVED', reason: 'Fixed', note: 'By phone', version: 3 },
      ]),
    );
  });

  it('keeps the dialog and the text when the server refuses, then retries on the fresh version', async () => {
    const user = userEvent.setup();
    const state = setup();
    renderApp(detailPath);
    const dialog = await openDialog(user);
    const summary = within(dialog).getByRole('textbox', { name: 'Resolution summary' });
    await user.type(summary, 'Fixed');
    // Someone else changes the ticket while the dialog is open.
    state.ticket = { ...state.ticket, version: 4 };
    await user.click(within(dialog).getByRole('button', { name: 'Resolve ticket' }));
    expect(await within(dialog).findByRole('alert')).toHaveTextContent(
      'The ticket was changed since it was read.',
    );
    expect(summary).toHaveValue('Fixed');

    // Accepted once the refused attempt has made the page read the ticket again.
    await waitFor(async () => {
      if (state.transitions.length === 0) {
        await user.click(within(dialog).getByRole('button', { name: 'Resolve ticket' }));
      }
      expect(state.transitions).toEqual([{ target: 'RESOLVED', reason: 'Fixed', version: 4 }]);
    });
  });

  it('maps server field errors onto the dialog', async () => {
    const user = userEvent.setup();
    setup();
    server.use(
      rest.post(api(`/tickets/${TICKET_ID}/status-transitions`), () =>
        problem(400, 'Invalid request content.', [
          { field: 'reason', message: 'size must be at most 500' },
        ]),
      ),
    );
    renderApp(detailPath);
    const dialog = await openDialog(user);
    const summary = within(dialog).getByRole('textbox', { name: 'Resolution summary' });
    await user.type(summary, 'Fixed');
    await user.click(within(dialog).getByRole('button', { name: 'Resolve ticket' }));
    expect(await within(dialog).findByRole('alert')).toHaveTextContent(
      'Some fields need attention.',
    );
    expect(summary).toHaveAccessibleDescription('size must be at most 500');
  });

  it('closes on Cancel and on Escape without resolving', async () => {
    const user = userEvent.setup();
    const state = setup();
    renderApp(detailPath);
    const dialog = await openDialog(user);
    await user.click(within(dialog).getByRole('button', { name: 'Cancel' }));
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();

    fireEvent(await openDialog(user), new Event('cancel', { cancelable: true }));
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(state.transitions).toEqual([]);
  });

  it('lets a viewer read the cycles but not resolve', async () => {
    server.use(...signedInHandlers({ ...testUser, role: 'VIEWER' }));
    setup();
    renderApp(tabPath);
    expect(await cycle(1)).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Resolve' })).not.toBeInTheDocument();
  });

  it.each([
    ['resolved', ticketFixture({ status: 'RESOLVED', allowedTargets: ['REOPENED'] })],
    ['archived', ticketFixture({ status: 'ARCHIVED', allowedTargets: ['RESOLVED'] })],
  ])('does not offer to resolve a ticket already %s', async (_name, ticket) => {
    setup(resolutionState([closedCycleFixture()], ticket));
    renderApp(tabPath);
    expect(await cycle(1)).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Resolve' })).not.toBeInTheDocument();
  });

  it('explains a ticket without cycles', async () => {
    setup(resolutionState([]));
    renderApp(tabPath);
    expect(await screen.findByText('No resolution cycles')).toBeInTheDocument();
  });

  it('shows a loading skeleton first, and the error with a retry', async () => {
    const user = userEvent.setup();
    const state = setup();
    let calls = 0;
    server.use(
      rest.get(api(`/tickets/${TICKET_ID}/resolution-cycles`), () => {
        calls += 1;
        // 4xx: not retried by the query client, so the error shows at once.
        return calls === 1 ? problem(403, 'Not allowed.') : HttpResponse.json(state.cycles);
      }),
    );
    renderApp(tabPath);
    expect(await screen.findByText('Loading resolutions…')).toBeInTheDocument();
    const alert = await screen.findByRole('alert');
    expect(alert).toHaveTextContent('Not allowed.');
    await user.click(within(alert).getByRole('button', { name: 'Try again' }));
    expect(await cycle(1)).toBeInTheDocument();
  });

  it.each(THEMES)('has no axe violations in the %s theme, dialog open', async (theme) => {
    const user = userEvent.setup();
    document.documentElement.dataset.theme = theme;
    setup(resolutionState([closedCycleFixture()], ticketFixture()));
    renderApp(tabPath);
    await cycle(1);
    expect(await axeViolations(document.body)).toEqual([]);
    await openDialog(user);
    expect(await axeViolations(document.body)).toEqual([]);
  });
});
