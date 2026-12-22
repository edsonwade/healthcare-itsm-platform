import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http as rest, HttpResponse } from 'msw';
import { afterEach, beforeAll, describe, expect, it } from 'vitest';
import { clearAccessToken } from '@/lib/auth/tokenStore';
import { axeViolations, THEMES } from '@/test/a11y';
import { signedInHandlers, testUser } from '@/test/msw/authHandlers';
import {
  INVESTIGATION_ID,
  investigationFixture,
  investigationHandlers,
  investigationState,
  sessionFixture,
} from '@/test/msw/investigationHandlers';
import { api, server } from '@/test/msw/server';
import { problem, ticketFixture, TICKET_ID } from '@/test/msw/ticketHandlers';
import { renderApp } from '@/test/renderApp';

const tabPath = `/tickets/${TICKET_ID}?tab=investigations`;

function setup(state = investigationState()) {
  server.use(...investigationHandlers(state));
  return state;
}

const card = async (name = 'Check the VPN gateway logs') => screen.findByRole('article', { name });

describe('Investigations tab', () => {
  beforeAll(async () => {
    await import('@/features/tickets/pages/TicketDetailPage');
  });

  afterEach(() => {
    clearAccessToken();
    delete document.documentElement.dataset.theme;
  });

  it('lists the investigations with their fields and both times shown apart', async () => {
    setup();
    renderApp(tabPath);
    expect(await screen.findByRole('tab', { name: 'Investigations' })).toHaveAttribute(
      'aria-selected',
      'true',
    );
    const item = await card();
    expect(within(item).getByText('Open')).toBeInTheDocument();
    expect(within(item).getByText('Tunnel closes every 60 minutes.')).toBeInTheDocument();
    expect(within(item).getByText('Rekey timer set to 3600 s.')).toBeInTheDocument();
    expect(within(item).queryByText('Root cause')).not.toBeInTheDocument();

    const active = within(item).getByRole('timer', { name: 'Active working time' });
    const elapsed = within(item).getByRole('timer', { name: 'Elapsed time' });
    expect(active).toHaveTextContent('20m');
    expect(elapsed).toHaveTextContent('1h 00m');
    expect(active).not.toBe(elapsed);
  });

  it('records a new investigation, blank fields sent as null', async () => {
    const user = userEvent.setup();
    const state = setup(investigationState([]));
    renderApp(tabPath);
    expect(await screen.findByText('No investigations yet')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'New investigation' }));
    const form = screen.getByRole('form', { name: 'New investigation' });
    await user.click(within(form).getByRole('button', { name: 'Record investigation' }));
    expect(within(form).getByRole('textbox', { name: 'Title' })).toHaveAccessibleDescription(
      'This field is required.',
    );

    await user.type(within(form).getByRole('textbox', { name: 'Title' }), 'Replay the rekey');
    await user.type(within(form).getByRole('textbox', { name: 'Symptoms' }), 'Drops at :00');
    await user.click(within(form).getByRole('button', { name: 'Record investigation' }));

    expect(await card('Replay the rekey')).toBeInTheDocument();
    expect(screen.queryByRole('form', { name: 'New investigation' })).not.toBeInTheDocument();
    expect(state.calls).toEqual([
      {
        method: 'POST',
        path: 'record',
        body: {
          title: 'Replay the rekey',
          symptoms: 'Drops at :00',
          notes: null,
          findings: null,
          rootCause: null,
          actionsTaken: null,
        },
      },
    ]);
  });

  it('shows why the server refused to record it (no resolution cycle)', async () => {
    const user = userEvent.setup();
    setup(investigationState([]));
    server.use(
      rest.post(api(`/tickets/${TICKET_ID}/investigations`), () =>
        problem(409, 'The ticket has no open resolution cycle.'),
      ),
    );
    renderApp(tabPath);
    await user.click(await screen.findByRole('button', { name: 'New investigation' }));
    await user.type(screen.getByRole('textbox', { name: 'Title' }), 'Gateway');
    await user.click(screen.getByRole('button', { name: 'Record investigation' }));
    expect(await screen.findByRole('alert')).toHaveTextContent(
      'The ticket has no open resolution cycle.',
    );
    expect(screen.getByRole('form', { name: 'New investigation' })).toBeInTheDocument();
  });

  it('maps server field errors onto the form', async () => {
    const user = userEvent.setup();
    setup(investigationState([]));
    server.use(
      rest.post(api(`/tickets/${TICKET_ID}/investigations`), () =>
        problem(400, 'Invalid request content.', [
          { field: 'findings', message: 'size must be at most 20000' },
        ]),
      ),
    );
    renderApp(tabPath);
    await user.click(await screen.findByRole('button', { name: 'New investigation' }));
    await user.type(screen.getByRole('textbox', { name: 'Title' }), 'Gateway');
    await user.click(screen.getByRole('button', { name: 'Record investigation' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Some fields need attention.');
    expect(screen.getByRole('textbox', { name: 'Findings' })).toHaveAccessibleDescription(
      'size must be at most 20000',
    );
  });

  it('starts, then pauses the session of the signed-in user', async () => {
    const user = userEvent.setup();
    const state = setup();
    renderApp(tabPath);
    const item = await card();
    await user.click(within(item).getByRole('button', { name: 'Resume session' }));
    expect(await within(item).findByRole('button', { name: 'Pause session' })).toBeInTheDocument();
    expect(within(item).getByText('Your session is running')).toBeInTheDocument();

    await user.click(within(item).getByRole('button', { name: 'Pause session' }));
    expect(await within(item).findByRole('button', { name: 'Resume session' })).toBeInTheDocument();
    expect(state.calls.map((call) => call.path)).toEqual([
      `${INVESTIGATION_ID}/sessions/start`,
      `${INVESTIGATION_ID}/sessions/pause`,
    ]);
  });

  it('blocks starting here while the user runs a session on another investigation', async () => {
    setup(
      investigationState(
        [investigationFixture()],
        sessionFixture({ investigationId: 'another', running: true, stoppedAt: null }),
      ),
    );
    renderApp(tabPath);
    const item = await card();
    await waitFor(() =>
      expect(within(item).getByRole('button', { name: 'Resume session' })).toBeDisabled(),
    );
    expect(
      within(item).getByText(
        'You have a session running on another investigation. Pause or stop it first.',
      ),
    ).toBeInTheDocument();
  });

  it('shows a refused session action', async () => {
    const user = userEvent.setup();
    setup();
    server.use(
      rest.post(api(`/investigations/${INVESTIGATION_ID}/sessions/start`), () =>
        problem(409, 'You already have a running session. Pause or stop it first.'),
      ),
    );
    renderApp(tabPath);
    const item = await card();
    await user.click(within(item).getByRole('button', { name: 'Resume session' }));
    expect(await within(item).findByRole('alert')).toHaveTextContent(
      'You already have a running session. Pause or stop it first.',
    );
  });

  it('edits an investigation with the version it read', async () => {
    const user = userEvent.setup();
    const state = setup();
    renderApp(tabPath);
    const item = await card();
    await user.click(within(item).getByRole('button', { name: 'Edit Check the VPN gateway logs' }));
    const form = screen.getByRole('form', { name: 'Edit Check the VPN gateway logs' });
    expect(within(form).getByRole('textbox', { name: 'Title' })).toHaveValue(
      'Check the VPN gateway logs',
    );
    await user.type(within(form).getByRole('textbox', { name: 'Root cause' }), 'Rekey interval');
    await user.click(within(form).getByRole('button', { name: 'Save changes' }));

    const updated = await card();
    expect(within(updated).getByText('Rekey interval')).toBeInTheDocument();
    expect(state.calls[0]).toMatchObject({
      method: 'PUT',
      path: INVESTIGATION_ID,
      body: { rootCause: 'Rekey interval', notes: null, version: 2 },
    });
  });

  it('completes an investigation after confirming', async () => {
    const user = userEvent.setup();
    const state = setup();
    renderApp(tabPath);
    const item = await card();
    await user.click(
      within(item).getByRole('button', { name: 'Complete Check the VPN gateway logs' }),
    );
    const dialog = screen.getByRole('dialog', { name: 'Complete investigation' });
    await user.click(within(dialog).getByRole('button', { name: 'Complete investigation' }));

    await waitFor(() =>
      expect(screen.queryByRole('dialog', { name: 'Complete investigation' })).toBeNull(),
    );
    const done = await card();
    expect(within(done).getAllByText('Completed').length).toBeGreaterThan(0);
    expect(within(done).queryByRole('button')).not.toBeInTheDocument();
    expect(state.calls).toEqual([
      { method: 'POST', path: `${INVESTIGATION_ID}/completion`, body: { version: 2 } },
    ]);
  });

  it('is read-only for a viewer', async () => {
    server.use(...signedInHandlers({ ...testUser, role: 'VIEWER' }));
    setup();
    renderApp(tabPath);
    const item = await card();
    expect(within(item).getByRole('timer', { name: 'Active working time' })).toBeInTheDocument();
    expect(within(item).queryByRole('button')).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'New investigation' })).not.toBeInTheDocument();
  });

  it('is read-only on an archived ticket', async () => {
    setup(investigationState([]));
    server.use(
      rest.get(api(`/tickets/${TICKET_ID}`), () =>
        HttpResponse.json(ticketFixture({ status: 'ARCHIVED' })),
      ),
    );
    renderApp(tabPath);
    expect(await screen.findByText('No investigations yet')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'New investigation' })).not.toBeInTheDocument();
  });

  it('shows the error with a retry, and a loading skeleton first', async () => {
    const user = userEvent.setup();
    const state = setup(investigationState([]));
    let calls = 0;
    server.use(
      rest.get(api(`/tickets/${TICKET_ID}/investigations`), () => {
        calls += 1;
        // 4xx: not retried by the query client, so the error shows at once.
        return calls === 1 ? problem(403, 'Not allowed.') : HttpResponse.json(state.investigations);
      }),
    );
    renderApp(tabPath);
    expect(await screen.findByText('Loading investigations…')).toBeInTheDocument();
    const alert = await screen.findByRole('alert');
    expect(alert).toHaveTextContent('Not allowed.');
    await user.click(within(alert).getByRole('button', { name: 'Try again' }));
    expect(await screen.findByText('No investigations yet')).toBeInTheDocument();
  });

  it.each(THEMES)('has no axe violations in the %s theme', async (theme) => {
    document.documentElement.dataset.theme = theme;
    setup();
    renderApp(tabPath);
    await card();
    expect(await axeViolations(document.body)).toEqual([]);
  });
});
