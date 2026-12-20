import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http as rest, HttpResponse } from 'msw';
import { afterEach, beforeAll, describe, expect, it } from 'vitest';
import { clearAccessToken } from '@/lib/auth/tokenStore';
import { axeViolations, THEMES } from '@/test/a11y';
import { signedInHandlers, testUser } from '@/test/msw/authHandlers';
import { api, server } from '@/test/msw/server';
import {
  calendarFixture,
  policyFixture,
  priorityId,
  problem,
  slaHandlers,
} from '@/test/msw/slaHandlers';
import { currentUrl, renderApp } from '@/test/renderApp';

const asViewer = () => server.use(...signedInHandlers({ ...testUser, role: 'VIEWER' }));

describe('SLA settings pages', () => {
  beforeAll(async () => {
    await import('../pages/SlaPoliciesPage');
    await import('../pages/SlaCalendarsPage');
  });

  afterEach(() => {
    clearAccessToken();
  });

  describe('policies', () => {
    it('lists each priority with its active version or "SLA not configured"', async () => {
      server.use(...slaHandlers());
      renderApp('/settings/sla/policies');

      const list = await screen.findByRole('list', { name: 'Policies by priority' });
      const items = within(list).getAllByRole('listitem');
      expect(items).toHaveLength(5);
      expect(items[0]).toHaveTextContent('4h 00m');
      expect(items[0]).toHaveTextContent('Business hours · Lisbon office');
      expect(items[0]).toHaveTextContent('approaching 75% · critical 90%');
      expect(items[1]).toHaveTextContent('SLA not configured');
    });

    it('redirects /settings/sla to the policies', async () => {
      server.use(...slaHandlers());
      const { router } = renderApp('/settings/sla');
      await screen.findByRole('heading', { name: 'SLA policies' });
      expect(currentUrl(router)).toBe('/settings/sla/policies');
    });

    it('lets the owner publish a first version with nothing pre-filled', async () => {
      const bodies: unknown[] = [];
      server.use(
        ...slaHandlers(),
        rest.put(api('/sla/policies'), async ({ request }) => {
          bodies.push(await request.json());
          return HttpResponse.json({ ...policyFixture, id: 'new', priorityId: priorityId('P2') });
        }),
      );
      const user = userEvent.setup();
      renderApp('/settings/sla/policies');

      await user.click(await screen.findByRole('button', { name: 'Configure P2 policy' }));
      const form = screen.getByRole('form', { name: /SLA policy for P2/ });
      expect(within(form).getByRole('textbox', { name: /Resolution target — hours/ })).toHaveValue(
        '',
      );
      expect(within(form).getByRole('textbox', { name: /Approaching at/ })).toHaveValue('');

      await user.selectOptions(
        within(form).getByRole('combobox', { name: /Timing mode/ }),
        'BUSINESS',
      );
      await user.selectOptions(
        within(form).getByRole('combobox', { name: /Business calendar/ }),
        calendarFixture.id,
      );
      await user.type(
        within(form).getByRole('textbox', { name: /Resolution target — hours/ }),
        '8',
      );
      await user.type(
        within(form).getByRole('textbox', { name: /Resolution target — minutes/ }),
        '30',
      );
      await user.type(within(form).getByRole('textbox', { name: /Approaching at/ }), '70');
      await user.type(within(form).getByRole('textbox', { name: /Critical at/ }), '90');
      await user.type(within(form).getByRole('textbox', { name: /Escalation/ }), '100, 150');
      await user.click(within(form).getByRole('checkbox', { name: /Waiting pauses/ }));
      await user.click(within(form).getByRole('button', { name: 'Publish new version' }));

      await waitFor(() => expect(bodies).toHaveLength(1));
      expect(bodies[0]).toEqual({
        priorityCode: 'P2',
        timingMode: 'BUSINESS',
        calendarId: calendarFixture.id,
        targetResolutionSeconds: 8 * 3_600 + 30 * 60,
        targetResponseSeconds: null,
        waitingPausesClock: true,
        warningPct: 70,
        criticalPct: 90,
        escalationThresholds: [100, 150],
      });
      await waitFor(() =>
        expect(screen.queryByRole('form', { name: /SLA policy for P2/ })).not.toBeInTheDocument(),
      );
    });

    it('checks the form before sending: targets, thresholds and the calendar', async () => {
      let sent = false;
      server.use(
        ...slaHandlers(),
        rest.put(api('/sla/policies'), () => {
          sent = true;
          return HttpResponse.json(policyFixture);
        }),
      );
      const user = userEvent.setup();
      renderApp('/settings/sla/policies');

      await user.click(await screen.findByRole('button', { name: 'Configure P3 policy' }));
      const form = screen.getByRole('form', { name: /SLA policy for P3/ });
      await user.selectOptions(
        within(form).getByRole('combobox', { name: /Timing mode/ }),
        'BUSINESS',
      );
      await user.type(within(form).getByRole('textbox', { name: /Approaching at/ }), '90');
      await user.type(within(form).getByRole('textbox', { name: /Critical at/ }), '80');
      await user.click(within(form).getByRole('button', { name: 'Publish new version' }));

      expect(await within(form).findByText('Enter the resolution target.')).toBeInTheDocument();
      expect(
        within(form).getByText('The critical threshold must be above the warning threshold.'),
      ).toBeInTheDocument();
      expect(
        within(form).getByText('Business hours need a business calendar.'),
      ).toBeInTheDocument();
      expect(sent).toBe(false);
    });

    it('maps server errors to the fields', async () => {
      server.use(
        ...slaHandlers(),
        rest.put(api('/sla/policies'), () =>
          problem(400, 'Invalid request', [
            { field: 'targetResolutionSeconds', message: 'must be greater than 0' },
          ]),
        ),
      );
      const user = userEvent.setup();
      renderApp('/settings/sla/policies');

      await user.click(await screen.findByRole('button', { name: 'Edit P1 policy' }));
      const form = screen.getByRole('form', { name: /SLA policy for P1/ });
      // The current version is the starting point of the new one.
      expect(within(form).getByRole('textbox', { name: /Resolution target — hours/ })).toHaveValue(
        '4',
      );
      await user.click(within(form).getByRole('button', { name: 'Publish new version' }));

      expect(await within(form).findByText('must be greater than 0')).toBeInTheDocument();
      expect(
        within(form).getByRole('textbox', { name: /Resolution target — hours/ }),
      ).toHaveAttribute('aria-invalid', 'true');
      expect(within(form).getByRole('alert')).toHaveTextContent('Some fields need attention.');
    });

    it('retires a version after confirmation', async () => {
      const deleted: string[] = [];
      server.use(
        ...slaHandlers(),
        rest.delete(api('/sla/policies/:id'), ({ params }) => {
          deleted.push(String(params.id));
          return HttpResponse.json({ ...policyFixture, active: false });
        }),
      );
      const user = userEvent.setup();
      renderApp('/settings/sla/policies');

      await user.click(await screen.findByRole('button', { name: 'Retire P1 policy' }));
      const confirm = screen.getByRole('alertdialog', { name: 'Retire the P1 policy' });
      await user.click(within(confirm).getByRole('button', { name: 'Retire policy' }));
      await waitFor(() => expect(deleted).toEqual([policyFixture.id]));
    });

    it('is read-only for a viewer', async () => {
      asViewer();
      server.use(...slaHandlers());
      renderApp('/settings/sla/policies');

      await screen.findByRole('list', { name: 'Policies by priority' });
      expect(
        screen.queryByRole('button', { name: /Configure|Edit|Retire/ }),
      ).not.toBeInTheDocument();
      expect(screen.getByText('Only the owner can change SLA policies.')).toBeInTheDocument();
    });

    it('shows an error state with retry', async () => {
      // A 4xx: the app's QueryClient retries 5xx with backoff before giving up.
      server.use(...slaHandlers());
      // A later use() takes precedence over the default handler for the same path.
      server.use(rest.get(api('/sla/policies'), () => problem(403, 'Access denied')));
      renderApp('/settings/sla/policies');

      const alert = await screen.findByRole('alert');
      expect(alert).toHaveTextContent('SLA policies could not be loaded');
      expect(alert).toHaveTextContent('Access denied');
      server.resetHandlers();
      server.use(...slaHandlers());
      await userEvent.setup().click(within(alert).getByRole('button', { name: 'Try again' }));
      expect(await screen.findByRole('list', { name: 'Policies by priority' })).toBeInTheDocument();
    });

    it.each(THEMES)('has no axe violations with the form open (%s theme)', async (theme) => {
      document.documentElement.dataset.theme = theme;
      server.use(...slaHandlers());
      const user = userEvent.setup();
      const { container } = renderApp('/settings/sla/policies');
      await user.click(await screen.findByRole('button', { name: 'Edit P1 policy' }));
      expect(await axeViolations(container)).toEqual([]);
    });
  });

  describe('calendars', () => {
    it('shows an empty state with the next action', async () => {
      server.use(...slaHandlers({ calendars: [] }));
      renderApp('/settings/sla/calendars');

      expect(await screen.findByText('No business calendars')).toBeInTheDocument();
      expect(screen.getByRole('button', { name: 'Create a calendar' })).toBeInTheDocument();
    });

    it('summarizes windows, zone, default flag and holidays', async () => {
      server.use(...slaHandlers());
      renderApp('/settings/sla/calendars');

      const item = within(
        await screen.findByRole('list', { name: 'Business calendars' }),
      ).getByRole('listitem');
      expect(item).toHaveTextContent('Lisbon office');
      expect(item).toHaveTextContent('Europe/Lisbon');
      expect(item).toHaveTextContent('Default');
      expect(item).toHaveTextContent('Mon09:00–13:00, 14:00–18:00');
      expect(item).toHaveTextContent('1 holiday');
    });

    it('creates a calendar with windows and a holiday', async () => {
      const bodies: unknown[] = [];
      server.use(
        ...slaHandlers({ calendars: [] }),
        rest.post(api('/sla/calendars'), async ({ request }) => {
          bodies.push(await request.json());
          return HttpResponse.json({ ...calendarFixture, id: 'new' }, { status: 201 });
        }),
      );
      const user = userEvent.setup();
      renderApp('/settings/sla/calendars');

      await user.click(await screen.findByRole('button', { name: 'New calendar' }));
      const form = screen.getByRole('form', { name: 'New business calendar' });
      await user.type(within(form).getByRole('textbox', { name: /Name/ }), 'Porto');
      await user.type(within(form).getByRole('textbox', { name: /Time zone/ }), 'Europe/Lisbon');
      await user.click(within(form).getByRole('button', { name: 'Add working window' }));
      await user.selectOptions(
        within(form).getByRole('combobox', { name: 'Window 1 day' }),
        'TUESDAY',
      );
      await user.type(within(form).getByRole('textbox', { name: 'Window 1 start' }), '08:30');
      await user.type(within(form).getByRole('textbox', { name: 'Window 1 end' }), '24:00');
      await user.click(within(form).getByRole('button', { name: 'Add holiday' }));
      await user.type(within(form).getByLabelText('Holiday 1 date'), '2026-06-10');
      await user.type(
        within(form).getByRole('textbox', { name: 'Holiday 1 description' }),
        'Portugal Day',
      );
      await user.click(within(form).getByRole('checkbox', { name: 'Every year' }));
      await user.click(within(form).getByRole('button', { name: 'Create calendar' }));

      await waitFor(() => expect(bodies).toHaveLength(1));
      expect(bodies[0]).toEqual({
        name: 'Porto',
        zoneId: 'Europe/Lisbon',
        defaultCalendar: false,
        workingHours: [{ day: 'TUESDAY', start: '08:30', end: '24:00' }],
        holidays: [{ date: '2026-06-10', description: 'Portugal Day', recurringYearly: true }],
        version: null,
      });
    });

    it('refuses overlapping windows, an unknown zone and duplicate holidays before sending', async () => {
      server.use(...slaHandlers({ calendars: [] }));
      const user = userEvent.setup();
      renderApp('/settings/sla/calendars');

      await user.click(await screen.findByRole('button', { name: 'New calendar' }));
      const form = screen.getByRole('form', { name: 'New business calendar' });
      await user.type(within(form).getByRole('textbox', { name: /Name/ }), 'X');
      await user.type(within(form).getByRole('textbox', { name: /Time zone/ }), 'Mars/Olympus');
      await user.click(within(form).getByRole('button', { name: 'Add working window' }));
      await user.click(within(form).getByRole('button', { name: 'Add working window' }));
      await user.type(within(form).getByRole('textbox', { name: 'Window 1 start' }), '09:00');
      await user.type(within(form).getByRole('textbox', { name: 'Window 1 end' }), '13:00');
      await user.type(within(form).getByRole('textbox', { name: 'Window 2 start' }), '12:00');
      await user.type(within(form).getByRole('textbox', { name: 'Window 2 end' }), '11:00');
      await user.click(within(form).getByRole('button', { name: 'Add holiday' }));
      await user.click(within(form).getByRole('button', { name: 'Add holiday' }));
      await user.type(within(form).getByLabelText('Holiday 1 date'), '2026-12-25');
      await user.type(within(form).getByLabelText('Holiday 2 date'), '2026-12-25');
      await user.click(within(form).getByRole('button', { name: 'Create calendar' }));

      expect(await within(form).findByText('Unknown time zone.')).toBeInTheDocument();
      expect(
        within(form).getByText('Overlaps another window on the same day.'),
      ).toBeInTheDocument();
      expect(within(form).getByText('The end must be after the start.')).toBeInTheDocument();
      expect(within(form).getByText('This date is already listed.')).toBeInTheDocument();
    });

    it('saves with the version read and maps a taken name (409) to the name field', async () => {
      const bodies: unknown[] = [];
      server.use(
        ...slaHandlers(),
        rest.put(api(`/sla/calendars/${calendarFixture.id}`), async ({ request }) => {
          bodies.push(await request.json());
          return problem(409, 'A business calendar named Lisbon office already exists');
        }),
      );
      const user = userEvent.setup();
      renderApp('/settings/sla/calendars');

      await user.click(await screen.findByRole('button', { name: 'Edit Lisbon office' }));
      const form = screen.getByRole('form', { name: 'Edit Lisbon office' });
      expect(within(form).getByRole('textbox', { name: 'Window 2 start' })).toHaveValue('14:00');
      await user.click(within(form).getByRole('button', { name: 'Save calendar' }));

      await waitFor(() => expect(bodies).toHaveLength(1));
      expect(bodies[0]).toMatchObject({ version: 3, name: 'Lisbon office' });
      expect(await within(form).findAllByText(/already exists/)).toHaveLength(2);
      expect(within(form).getByRole('textbox', { name: /Name/ })).toHaveAttribute(
        'aria-invalid',
        'true',
      );
    });

    it('is read-only for a viewer', async () => {
      asViewer();
      server.use(...slaHandlers());
      renderApp('/settings/sla/calendars');

      await screen.findByRole('list', { name: 'Business calendars' });
      expect(screen.queryByRole('button', { name: /New calendar|Edit/ })).not.toBeInTheDocument();
      expect(screen.getByText('Only the owner can change business calendars.')).toBeInTheDocument();
    });

    it.each(THEMES)('has no axe violations with the form open (%s theme)', async (theme) => {
      document.documentElement.dataset.theme = theme;
      server.use(...slaHandlers());
      const user = userEvent.setup();
      const { container } = renderApp('/settings/sla/calendars');
      await user.click(await screen.findByRole('button', { name: 'Edit Lisbon office' }));
      expect(await axeViolations(container)).toEqual([]);
    });
  });
});
