import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http as rest, HttpResponse } from 'msw';
import { afterEach, beforeAll, beforeEach, describe, expect, it, vi } from 'vitest';
import { clearAccessToken } from '@/lib/auth/tokenStore';
import { axeViolations, THEMES } from '@/test/a11y';
import { signedInHandlers, testUser } from '@/test/msw/authHandlers';
import { api, server } from '@/test/msw/server';
import {
  CATEGORY_HARDWARE,
  CATEGORY_NETWORK,
  problem,
  SUBCATEGORY_VPN,
  TAG_URGENT,
  TAG_VIP,
  ticketFixture,
  TICKET_ID,
} from '@/test/msw/ticketHandlers';
import { currentUrl, renderApp } from '@/test/renderApp';

const NEW_ID = '00000000-0000-4000-8000-0000000000b9';

/** Records every `POST /tickets` body and answers with `respond`. */
function recordRegister(
  bodies: unknown[],
  respond: () => Response = () =>
    HttpResponse.json(ticketFixture({ id: NEW_ID, status: 'NEW' }), { status: 201 }),
) {
  server.use(
    rest.post(api('/tickets'), async ({ request }) => {
      bodies.push(await request.json());
      return respond();
    }),
    rest.get(api(`/tickets/${NEW_ID}`), () =>
      HttpResponse.json(ticketFixture({ id: NEW_ID, status: 'NEW' })),
    ),
  );
}

async function fillQuick(user: ReturnType<typeof userEvent.setup>) {
  await user.type(await screen.findByRole('textbox', { name: /EasyVista reference/ }), 'EV-2001');
  await user.type(screen.getByRole('textbox', { name: /Subject/ }), 'Outlook keeps crashing');
  await user.selectOptions(screen.getByRole('combobox', { name: /Priority/ }), 'P1');
}

describe('ticket register and edit forms', () => {
  beforeAll(async () => {
    await import('../pages/TicketRegisterPage');
    await import('../pages/TicketEditPage');
  });

  beforeEach(() => {
    // Only Date is faked: "now" is the default received time (MSW and user-event keep real timers).
    vi.useFakeTimers({ toFake: ['Date'] });
    vi.setSystemTime(new Date('2026-12-15T12:00:00Z'));
  });

  afterEach(() => {
    vi.useRealTimers();
    clearAccessToken();
    delete document.documentElement.dataset.theme;
  });

  describe('Quick register', () => {
    it('asks only for the four required fields and registers the ticket', async () => {
      const user = userEvent.setup();
      const bodies: unknown[] = [];
      recordRegister(bodies);
      const { router } = renderApp('/tickets/new');

      expect(
        await screen.findByRole('heading', { level: 1, name: 'Register ticket' }),
      ).toBeVisible();
      const form = screen.getByRole('form', { name: 'Register ticket' });
      expect(within(form).queryByRole('textbox', { name: 'Description' })).not.toBeInTheDocument();
      // Received at defaults to now, in the profile time zone (Europe/Lisbon, UTC+0 in December).
      expect(screen.getByLabelText(/Received at/)).toHaveValue('2026-12-15T12:00');
      expect(screen.getByText('Time zone: Europe/Lisbon')).toBeInTheDocument();

      await fillQuick(user);
      await user.click(screen.getByRole('button', { name: 'Register ticket' }));

      await waitFor(() => expect(currentUrl(router)).toBe(`/tickets/${NEW_ID}`));
      expect(bodies).toEqual([
        {
          easyVistaReference: 'EV-2001',
          subject: 'Outlook keeps crashing',
          priorityCode: 'P1',
          receivedAt: '2026-12-15T12:00:00.000Z',
        },
      ]);
    });

    it('validates on the client before sending anything', async () => {
      const user = userEvent.setup();
      const bodies: unknown[] = [];
      recordRegister(bodies);
      renderApp('/tickets/new');
      await user.click(await screen.findByRole('button', { name: 'Register ticket' }));

      const reference = screen.getByRole('textbox', { name: /EasyVista reference/ });
      expect(reference).toHaveAttribute('aria-invalid', 'true');
      expect(reference).toHaveAccessibleDescription('Enter the EasyVista reference.');
      expect(reference).toHaveFocus();
      expect(screen.getByText('Enter a subject.')).toBeInTheDocument();
      expect(bodies).toEqual([]);
    });

    it('maps the server 400 field errors onto the fields', async () => {
      const user = userEvent.setup();
      recordRegister([], () =>
        problem(400, 'Invalid request content.', [
          { field: 'subject', message: 'size must be between 0 and 255' },
          { field: 'receivedAt', message: 'must not be null' },
        ]),
      );
      renderApp('/tickets/new');
      await fillQuick(user);
      await user.click(screen.getByRole('button', { name: 'Register ticket' }));

      const subject = await screen.findByRole('textbox', { name: /Subject/ });
      await waitFor(() =>
        expect(subject).toHaveAccessibleDescription('size must be between 0 and 255'),
      );
      expect(subject).toHaveFocus();
      expect(screen.getByLabelText(/Received at/)).toHaveAccessibleDescription(
        'Time zone: Europe/Lisbon must not be null',
      );
      expect(screen.getByRole('alert')).toHaveTextContent('Some fields need attention.');
    });

    it('shows a duplicate reference (409) on the reference field', async () => {
      const user = userEvent.setup();
      recordRegister([], () => problem(409, 'EasyVista reference EV-2001 is already registered.'));
      const { router } = renderApp('/tickets/new');
      await fillQuick(user);
      await user.click(screen.getByRole('button', { name: 'Register ticket' }));

      const reference = screen.getByRole('textbox', { name: /EasyVista reference/ });
      await waitFor(() =>
        expect(reference).toHaveAccessibleDescription(
          'EasyVista reference EV-2001 is already registered.',
        ),
      );
      expect(currentUrl(router)).toBe('/tickets/new');
    });

    it('switches to the full form keeping what was typed, and sends the details', async () => {
      const user = userEvent.setup();
      const bodies: unknown[] = [];
      recordRegister(bodies);
      const { router } = renderApp('/tickets/new');
      await fillQuick(user);
      await user.click(screen.getByRole('button', { name: 'More fields' }));
      await waitFor(() => expect(currentUrl(router)).toBe('/tickets/new?mode=full'));

      expect(screen.getByRole('textbox', { name: /EasyVista reference/ })).toHaveValue('EV-2001');
      const subcategory = screen.getByRole('combobox', { name: 'Subcategory' });
      expect(subcategory).toBeDisabled();
      await user.selectOptions(
        await screen.findByRole('combobox', { name: 'Category' }),
        CATEGORY_NETWORK,
      );
      await user.selectOptions(subcategory, SUBCATEGORY_VPN);
      await user.type(screen.getByRole('textbox', { name: 'Requester' }), 'Rui Lopes');
      await user.type(screen.getByRole('textbox', { name: 'Description' }), 'Since the update.');
      await user.click(screen.getByRole('checkbox', { name: 'urgent' }));
      await user.click(screen.getByRole('checkbox', { name: 'vip' }));
      await user.click(screen.getByRole('button', { name: 'Register ticket' }));

      await waitFor(() => expect(bodies).toHaveLength(1));
      expect(bodies[0]).toEqual({
        easyVistaReference: 'EV-2001',
        subject: 'Outlook keeps crashing',
        priorityCode: 'P1',
        receivedAt: '2026-12-15T12:00:00.000Z',
        description: 'Since the update.',
        requesterName: 'Rui Lopes',
        categoryId: CATEGORY_NETWORK,
        subcategoryId: SUBCATEGORY_VPN,
        tagIds: [TAG_URGENT, TAG_VIP],
      });
    });

    it('maps an unknown tag (422) onto the tags', async () => {
      const user = userEvent.setup();
      recordRegister([], () => problem(422, 'Unknown tag.'));
      renderApp('/tickets/new?mode=full');
      await fillQuick(user);
      await user.click(await screen.findByRole('checkbox', { name: 'urgent' }));
      await user.click(screen.getByRole('button', { name: 'Register ticket' }));
      const tags = await screen.findByRole('group', { name: /Tags/ });
      await waitFor(() => expect(tags).toHaveAccessibleDescription('Unknown tag.'));
    });

    it('tells a read-only role it cannot register', async () => {
      server.use(...signedInHandlers({ ...testUser, role: 'VIEWER' }));
      renderApp('/tickets/new');
      expect(await screen.findByText(/Your role is read-only/)).toBeInTheDocument();
      expect(screen.queryByRole('form')).not.toBeInTheDocument();
    });

    it.each(THEMES)('has no axe violations in the %s theme (full form)', async (theme) => {
      document.documentElement.dataset.theme = theme;
      renderApp('/tickets/new?mode=full');
      await screen.findByRole('checkbox', { name: 'urgent' });
      expect(await axeViolations(document.body)).toEqual([]);
    });
  });

  describe('Edit', () => {
    it('loads the ticket and saves a full replacement with the version read', async () => {
      const user = userEvent.setup();
      const bodies: unknown[] = [];
      server.use(
        rest.put(api(`/tickets/${TICKET_ID}`), async ({ request }) => {
          bodies.push(await request.json());
          return HttpResponse.json(
            ticketFixture({ subject: 'VPN drops every 30 minutes', version: 4 }),
          );
        }),
      );
      const { router } = renderApp(`/tickets/${TICKET_ID}/edit`);

      const subject = await screen.findByRole('textbox', { name: /Subject/ });
      expect(subject).toHaveValue('VPN drops every hour');
      expect(screen.getByLabelText(/Received at/)).toHaveValue('2026-12-15T09:30');
      await waitFor(() =>
        expect(screen.getByRole('combobox', { name: 'Subcategory' })).toHaveValue(SUBCATEGORY_VPN),
      );
      expect(screen.getByRole('checkbox', { name: 'urgent' })).toBeChecked();

      await user.clear(subject);
      await user.type(subject, 'VPN drops every 30 minutes');
      await user.selectOptions(
        screen.getByRole('combobox', { name: 'Category' }),
        CATEGORY_HARDWARE,
      );
      await user.click(screen.getByRole('checkbox', { name: 'urgent' }));
      await user.click(screen.getByRole('button', { name: 'Save changes' }));

      await waitFor(() => expect(currentUrl(router)).toBe(`/tickets/${TICKET_ID}`));
      expect(bodies).toEqual([
        {
          easyVistaReference: 'EV-1001',
          subject: 'VPN drops every 30 minutes',
          priorityCode: 'P2',
          receivedAt: '2026-12-15T09:30:00.000Z',
          description: 'The VPN client disconnects.',
          errorMessage: 'ERR_TUNNEL_CLOSED',
          requesterName: 'Ana Costa',
          categoryId: CATEGORY_HARDWARE,
          tagIds: [],
          version: 3,
        },
      ]);
    });

    it('reports a stale version (409) and reloads the ticket', async () => {
      const user = userEvent.setup();
      let reads = 0;
      server.use(
        rest.get(api(`/tickets/${TICKET_ID}`), () => {
          reads += 1;
          return HttpResponse.json(
            reads === 1
              ? ticketFixture()
              : ticketFixture({ subject: 'Changed elsewhere', version: 5 }),
          );
        }),
        rest.put(api(`/tickets/${TICKET_ID}`), () =>
          problem(409, 'The ticket was changed by someone else.'),
        ),
      );
      renderApp(`/tickets/${TICKET_ID}/edit`);
      await screen.findByRole('textbox', { name: /Subject/ });
      await user.click(screen.getByRole('button', { name: 'Save changes' }));

      const alert = await screen.findByRole('alert');
      expect(alert).toHaveTextContent('The ticket was changed by someone else.');
      await user.click(within(alert).getByRole('button', { name: 'Reload ticket' }));
      await waitFor(() =>
        expect(screen.getByRole('textbox', { name: /Subject/ })).toHaveValue('Changed elsewhere'),
      );
      expect(screen.queryByRole('alert')).not.toBeInTheDocument();
    });

    it('does not offer editing an archived ticket', async () => {
      server.use(
        rest.get(api(`/tickets/${TICKET_ID}`), () =>
          HttpResponse.json(ticketFixture({ status: 'ARCHIVED' })),
        ),
      );
      renderApp(`/tickets/${TICKET_ID}/edit`);
      expect(await screen.findByText(/Archived tickets cannot be edited/)).toBeInTheDocument();
      expect(screen.queryByRole('form')).not.toBeInTheDocument();
    });

    it('shows not found for an unknown ticket', async () => {
      renderApp('/tickets/00000000-0000-4000-8000-000000000999/edit');
      expect(await screen.findByText('Ticket not found')).toBeInTheDocument();
    });
  });
});
