import { act, fireEvent, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http as rest, HttpResponse } from 'msw';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
// Loaded up front, so the first test does not also time the lazy route's import.
import '@/features/kanban/pages/KanbanPage';
import { axeViolations, THEMES } from '@/test/a11y';
import { signedInHandlers, testUser } from '@/test/msw/authHandlers';
import { boardTicket, boardTicketId, kanbanApi, ticketSla } from '@/test/msw/kanbanHandlers';
import { api, server } from '@/test/msw/server';
import { problem } from '@/test/msw/ticketHandlers';
import { currentUrl, renderApp } from '@/test/renderApp';

const column = (name: string) => screen.getByRole('region', { name });
const cardsIn = (name: string) =>
  within(column(name))
    .queryAllByRole('article')
    .map((card) => card.getAttribute('aria-label')?.split(' ')[0]);
const moveMenu = (reference: string) =>
  screen.getByRole('combobox', { name: `Move ${reference} to` });
const card = (reference: string) =>
  screen.findByRole('article', { name: new RegExp(`^${reference} `) });

const transitionsUrl = (n: number) => api(`/tickets/${boardTicketId(n)}/status-transitions`);

/** A response the test releases when it wants to. */
function gate() {
  let open: () => void = () => undefined;
  const opened = new Promise<void>((resolve) => {
    open = resolve;
  });
  return { opened, open: () => open() };
}

function serve(...args: Parameters<typeof kanbanApi>) {
  const backend = kanbanApi(...args);
  server.use(...backend.handlers);
  return backend;
}

describe('KanbanPage', () => {
  it('shows six columns with each ticket in the column of its status', async () => {
    serve([
      boardTicket(1, 'NEW'),
      boardTicket(2, 'TO_DO'),
      boardTicket(3, 'IN_PROGRESS'),
      boardTicket(4, 'WAITING'),
      boardTicket(5, 'RESOLVED'),
      boardTicket(6, 'REOPENED'),
      boardTicket(7, 'ARCHIVED'),
    ]);
    renderApp('/kanban');
    await card('EV-1');
    expect(
      ['New', 'To do', 'In progress', 'Waiting', 'Resolved', 'Reopened'].map((name) =>
        cardsIn(name),
      ),
    ).toEqual([['EV-1'], ['EV-2'], ['EV-3'], ['EV-4'], ['EV-5'], ['EV-6']]);
    expect(screen.queryByText('EV-7')).not.toBeInTheDocument();
  });

  it('shows priority, elapsed time and the SLA countdown on a card, linked to the ticket', async () => {
    const receivedAt = new Date(Date.now() - (26 * 3_600 + 5 * 60) * 1_000).toISOString();
    serve([boardTicket(1, 'IN_PROGRESS', { priorityCode: 'P1', receivedAt })], {
      [boardTicketId(1)]: { state: 'APPROACHING', remainingSeconds: 7_230 },
    });
    renderApp('/kanban');
    const view = within(await card('EV-1'));
    expect(view.getByText('Critical')).toBeInTheDocument();
    expect(view.getByText('Open for 1d 02h 05m')).toBeInTheDocument();
    expect(await view.findByText('Approaching')).toBeInTheDocument();
    expect(view.getByRole('timer')).toHaveTextContent('2h 00m left');
    expect(view.getByRole('link', { name: 'EV-1' })).toHaveAttribute(
      'href',
      `/tickets/${boardTicketId(1)}`,
    );
  });

  it('orders by urgency, and by deadline when chosen; the order stays in the URL', async () => {
    const user = userEvent.setup();
    serve([boardTicket(1, 'NEW'), boardTicket(2, 'NEW'), boardTicket(3, 'NEW')], {
      [boardTicketId(1)]: { state: 'WITHIN_SLA', deadlineAt: '2026-12-20T00:00:00Z' },
      [boardTicketId(2)]: { state: 'BREACHED', deadlineAt: '2026-12-22T00:00:00Z' },
      [boardTicketId(3)]: { state: 'CRITICAL', deadlineAt: '2026-12-21T00:00:00Z' },
    });
    const { router } = renderApp('/kanban');
    await waitFor(() => expect(cardsIn('New')).toEqual(['EV-2', 'EV-3', 'EV-1']));
    await user.selectOptions(screen.getByLabelText('Order cards by'), 'SLA deadline');
    await waitFor(() => expect(cardsIn('New')).toEqual(['EV-1', 'EV-3', 'EV-2']));
    expect(currentUrl(router)).toBe('/kanban?sort=deadline');
  });

  it('searches and filters by priority on the server, and by status in the columns', async () => {
    const user = userEvent.setup();
    const backend = serve([
      boardTicket(1, 'NEW', { subject: 'VPN down', priorityCode: 'P1' }),
      boardTicket(2, 'NEW', { subject: 'VPN slow', priorityCode: 'P4' }),
      boardTicket(3, 'WAITING', { subject: 'Printer', priorityCode: 'P1' }),
    ]);
    const { router } = renderApp('/kanban');
    await card('EV-3');

    await user.type(screen.getByRole('searchbox', { name: 'Search the board' }), 'vpn{Enter}');
    await waitFor(() => expect(screen.queryByText('EV-3')).not.toBeInTheDocument());
    await user.click(screen.getByRole('checkbox', { name: 'P1 Critical' }));
    await waitFor(() => expect(cardsIn('New')).toEqual(['EV-1']));
    await user.click(screen.getByRole('checkbox', { name: 'New' }));
    await waitFor(() =>
      expect(screen.queryByRole('region', { name: 'Waiting' })).not.toBeInTheDocument(),
    );
    expect(currentUrl(router)).toBe('/kanban?q=vpn&priority=P1&status=NEW');
    expect(backend.listRequests.at(-1)?.searchParams.get('q')).toBe('vpn');

    await user.click(screen.getByRole('button', { name: 'Clear filters' }));
    expect(await card('EV-3')).toBeInTheDocument();
    expect(currentUrl(router)).toBe('/kanban');
  });

  it('asks for the SLA of each ticket once', async () => {
    const backend = serve([boardTicket(1, 'NEW'), boardTicket(2, 'WAITING')]);
    renderApp('/kanban');
    await waitFor(() => expect(screen.getAllByText('SLA not configured')).toHaveLength(2));
    expect([...backend.slaRequests].sort()).toEqual([boardTicketId(1), boardTicketId(2)]);
  });

  it('loads every page of open tickets and only the latest resolved ones', async () => {
    const backend = serve([
      ...Array.from({ length: 201 }, (_, i) => boardTicket(i + 1, 'NEW')),
      ...Array.from({ length: 60 }, (_, i) => boardTicket(i + 1_001, 'RESOLVED')),
    ]);
    // Only the Resolved column on screen: 201 more cards would test nothing else, slowly.
    renderApp('/kanban?status=RESOLVED');
    expect(await screen.findByText(/Showing the 50 most recently updated/)).toBeInTheDocument();
    expect(within(column('Resolved')).getByText('60')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'All resolved tickets' })).toHaveAttribute(
      'href',
      '/tickets?status=RESOLVED',
    );
    const asked = backend.listRequests.map(({ searchParams }) =>
      ['page', 'size', 'sort'].map((name) => searchParams.get(name)).join(' '),
    );
    expect(asked.sort()).toEqual([
      '0 200 receivedAt,asc',
      '0 50 updatedAt,desc',
      '1 200 receivedAt,asc',
    ]);
  });

  describe('moving', () => {
    it('moves the card at once, before the server answers', async () => {
      const user = userEvent.setup();
      const backend = serve([boardTicket(1, 'NEW')]);
      const { opened, open } = gate();
      server.use(
        rest.post(transitionsUrl(1), async () => {
          await opened;
          const moved = boardTicket(1, 'IN_PROGRESS', { version: 2 });
          backend.store.set(moved.id, moved);
          return HttpResponse.json(moved);
        }),
      );
      renderApp('/kanban');
      await card('EV-1');
      await user.selectOptions(moveMenu('EV-1'), 'In progress');
      await waitFor(() => expect(cardsIn('In progress')).toEqual(['EV-1']));
      expect(cardsIn('New')).toEqual([]);
      // Its version is stale until the answer arrives, so it cannot be moved again yet.
      expect(moveMenu('EV-1')).toBeDisabled();
      open();
      await waitFor(() => expect(moveMenu('EV-1')).toBeEnabled());
      expect(cardsIn('In progress')).toEqual(['EV-1']);
    });

    it('puts the card back on 409, says why and reads the board again', async () => {
      const user = userEvent.setup();
      const backend = serve([boardTicket(1, 'NEW')]);
      const { opened, open } = gate();
      server.use(
        rest.post(transitionsUrl(1), async () => {
          await opened;
          return problem(409, 'The ticket was changed by someone else.');
        }),
      );
      renderApp('/kanban');
      await card('EV-1');
      const reads = backend.listRequests.length;
      await user.selectOptions(moveMenu('EV-1'), 'Waiting');
      await waitFor(() => expect(cardsIn('Waiting')).toEqual(['EV-1']));

      open();
      const alert = await screen.findByRole('alert');
      expect(alert).toHaveTextContent(
        'EV-1 was moved back to New. The ticket was changed by someone else.',
      );
      expect(cardsIn('New')).toEqual(['EV-1']);
      expect(cardsIn('Waiting')).toEqual([]);
      await waitFor(() => expect(backend.listRequests.length).toBeGreaterThan(reads));

      await user.click(within(alert).getByRole('button', { name: 'Dismiss' }));
      expect(screen.queryByRole('alert')).not.toBeInTheDocument();
    });

    it('a refused move does not undo another one, and is still reported', async () => {
      const user = userEvent.setup();
      serve([boardTicket(1, 'NEW'), boardTicket(2, 'NEW')]);
      const { opened, open } = gate();
      server.use(
        rest.post(transitionsUrl(1), async () => {
          await opened;
          return problem(409, 'Conflict.');
        }),
      );
      renderApp('/kanban');
      await card('EV-1');
      await user.selectOptions(moveMenu('EV-1'), 'To do');
      await user.selectOptions(moveMenu('EV-2'), 'To do');
      await waitFor(() => expect(moveMenu('EV-2')).toBeEnabled());
      open();
      expect(await screen.findByRole('alert')).toHaveTextContent('EV-1 was moved back to New.');
      expect(cardsIn('New')).toEqual(['EV-1']);
      expect(cardsIn('To do')).toEqual(['EV-2']);
    });

    it('sends the version last read, also for a second move', async () => {
      const user = userEvent.setup();
      const backend = serve([boardTicket(1, 'NEW')]);
      renderApp('/kanban');
      await card('EV-1');
      await user.selectOptions(moveMenu('EV-1'), 'To do');
      await waitFor(() => expect(moveMenu('EV-1')).toBeEnabled());
      await user.selectOptions(moveMenu('EV-1'), 'Waiting');
      await waitFor(() =>
        expect(backend.moves.map(({ body }) => body)).toEqual([
          { target: 'TO_DO', version: 1 },
          { target: 'WAITING', version: 2 },
        ]),
      );
    });

    it('offers only the moves the lifecycle allows', async () => {
      serve([boardTicket(1, 'RESOLVED')]);
      renderApp('/kanban');
      await card('EV-1');
      expect(
        within(moveMenu('EV-1'))
          .getAllByRole('option')
          .map((option) => option.textContent),
      ).toEqual(['Move to…', 'Reopened']);
    });

    it('gives focus back to the card after it changed column', async () => {
      const user = userEvent.setup();
      serve([boardTicket(1, 'NEW')]);
      renderApp('/kanban');
      await card('EV-1');
      await user.selectOptions(moveMenu('EV-1'), 'To do');
      await waitFor(() => expect(cardsIn('To do')).toEqual(['EV-1']));
      await waitFor(() => expect(moveMenu('EV-1')).toHaveFocus());
    });

    it('is read-only for a VIEWER', async () => {
      server.use(...signedInHandlers({ ...testUser, role: 'VIEWER' }));
      serve([boardTicket(1, 'NEW')]);
      renderApp('/kanban');
      await card('EV-1');
      expect(screen.queryByRole('combobox', { name: 'Move EV-1 to' })).not.toBeInTheDocument();
      expect(screen.queryByRole('button', { name: 'Drag EV-1' })).not.toBeInTheDocument();
    });
  });

  describe('reason dialog', () => {
    it('requires a summary to resolve and sends it with the note', async () => {
      const user = userEvent.setup();
      const backend = serve([boardTicket(1, 'IN_PROGRESS')]);
      renderApp('/kanban');
      await card('EV-1');
      await user.selectOptions(moveMenu('EV-1'), 'Resolved');
      const dialog = await screen.findByRole('dialog', { name: 'Resolve EV-1' });
      expect(within(dialog).getByLabelText(/Resolution summary/)).toHaveFocus();
      expect(await axeViolations(dialog)).toEqual([]);

      await user.click(within(dialog).getByRole('button', { name: 'Resolve ticket' }));
      expect(await within(dialog).findByText('This field is required.')).toBeInTheDocument();
      expect(cardsIn('In progress')).toEqual(['EV-1']);

      await user.type(within(dialog).getByLabelText(/Resolution summary/), ' Replaced cable ');
      await user.type(within(dialog).getByLabelText('Note (optional)'), 'Floor 2');
      await user.click(within(dialog).getByRole('button', { name: 'Resolve ticket' }));
      await waitFor(() => expect(cardsIn('Resolved')).toEqual(['EV-1']));
      expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
      await waitFor(() =>
        expect(backend.moves[0]?.body).toEqual({
          target: 'RESOLVED',
          reason: 'Replaced cable',
          note: 'Floor 2',
          version: 1,
        }),
      );
    });

    it('requires a reason to reopen', async () => {
      const user = userEvent.setup();
      const backend = serve([boardTicket(1, 'RESOLVED')]);
      renderApp('/kanban');
      await card('EV-1');
      await user.selectOptions(moveMenu('EV-1'), 'Reopened');
      const dialog = await screen.findByRole('dialog', { name: 'Reopen EV-1' });
      await user.type(within(dialog).getByLabelText(/Reason for reopening/), 'Failed again');
      await user.click(within(dialog).getByRole('button', { name: 'Reopen ticket' }));
      await waitFor(() => expect(cardsIn('Reopened')).toEqual(['EV-1']));
      await waitFor(() =>
        expect(backend.moves[0]?.body).toEqual({
          target: 'REOPENED',
          reason: 'Failed again',
          version: 1,
        }),
      );
    });

    it.each(['Cancel', 'Escape'])('%s leaves the ticket where it was', async (way) => {
      const user = userEvent.setup();
      const backend = serve([boardTicket(1, 'NEW')]);
      renderApp('/kanban');
      await card('EV-1');
      await user.selectOptions(moveMenu('EV-1'), 'Resolved');
      const dialog = await screen.findByRole('dialog');
      if (way === 'Cancel') {
        await user.click(within(dialog).getByRole('button', { name: 'Cancel' }));
      } else {
        // What the browser fires for Escape on a modal dialog.
        fireEvent(dialog, new Event('cancel', { cancelable: true }));
      }
      expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
      expect(cardsIn('New')).toEqual(['EV-1']);
      expect(backend.moves).toEqual([]);
    });
  });

  describe('dragging', () => {
    // jsdom has no layout: columns are 200 px wide, side by side, with the card inside.
    const COLUMN_WIDTH = 200;
    const rect = (x: number, y: number, width: number, height: number): DOMRect => ({
      x,
      y,
      width,
      height,
      left: x,
      top: y,
      right: x + width,
      bottom: y + height,
      toJSON: () => undefined,
    });

    beforeEach(() => {
      vi.spyOn(HTMLElement.prototype, 'getBoundingClientRect').mockImplementation(function (
        this: HTMLElement,
      ) {
        const section = this.closest('[data-kanban-column]');
        if (section !== null) {
          const all = [...document.querySelectorAll('[data-kanban-column]')];
          const left = all.indexOf(section) * COLUMN_WIDTH;
          return this === section
            ? rect(left, 0, COLUMN_WIDTH - 10, 600)
            : rect(left + 10, 50, COLUMN_WIDTH - 30, 100);
        }
        // dnd-kit positions the overlay with inline styles and measures its first child.
        const { left, top, width, height } = (
          this.style.width === '' ? (this.parentElement ?? this) : this
        ).style;
        return rect(
          parseFloat(left) || 0,
          parseFloat(top) || 0,
          parseFloat(width) || 0,
          parseFloat(height) || 0,
        );
      });
    });

    afterEach(() => {
      vi.restoreAllMocks();
    });

    const settle = () => act(() => new Promise((resolve) => setTimeout(resolve, 30)));
    const press = async (code: string) => {
      fireEvent.keyDown(document.activeElement ?? document.body, { code, key: code });
      await settle();
    };

    it('moves a ticket with the keyboard, skipping columns it cannot go to', async () => {
      const backend = serve([boardTicket(1, 'IN_PROGRESS')]);
      renderApp('/kanban');
      await card('EV-1');
      screen.getByRole('button', { name: 'Drag EV-1' }).focus();
      await press('Space');
      expect(await screen.findByText('Picked up EV-1.')).toBeInTheDocument();
      await press('ArrowLeft'); // To do
      expect(await screen.findByText('EV-1 is over To do.')).toBeInTheDocument();
      await press('ArrowLeft'); // New does not accept it: stays on To do
      expect(screen.getByText('EV-1 is over To do.')).toBeInTheDocument();
      await press('ArrowRight'); // skips its own column
      expect(await screen.findByText('EV-1 is over Waiting.')).toBeInTheDocument();
      await press('Space');
      await waitFor(() => expect(cardsIn('Waiting')).toEqual(['EV-1']));
      await waitFor(() =>
        expect(backend.moves.map(({ body }) => body)).toEqual([{ target: 'WAITING', version: 1 }]),
      );
    });

    it('does nothing when dropped where it was or cancelled with Escape', async () => {
      const backend = serve([boardTicket(1, 'NEW')]);
      renderApp('/kanban');
      await card('EV-1');
      screen.getByRole('button', { name: 'Drag EV-1' }).focus();
      await press('Space');
      await press('Space');
      expect(await screen.findByText('EV-1 was not moved.')).toBeInTheDocument();
      await press('Space');
      await press('ArrowRight');
      await press('Escape');
      expect(await screen.findByText('Move cancelled. EV-1 was not moved.')).toBeInTheDocument();
      expect(cardsIn('New')).toEqual(['EV-1']);
      expect(backend.moves).toEqual([]);
    });

    const dragWithMouse = async (reference: string, toX: number) => {
      fireEvent.mouseDown(await card(reference), { button: 0, clientX: 30, clientY: 60 });
      fireEvent.mouseMove(document, { clientX: 45, clientY: 60 });
      await settle();
      fireEvent.mouseMove(document, { clientX: toX, clientY: 60 });
      await settle();
      fireEvent.mouseUp(document, { clientX: toX, clientY: 60 });
      await settle();
    };

    it('moves a ticket with the mouse to the column under the pointer', async () => {
      const backend = serve([boardTicket(1, 'NEW')]);
      renderApp('/kanban');
      await dragWithMouse('EV-1', 2 * COLUMN_WIDTH + 50);
      await waitFor(() => expect(cardsIn('In progress')).toEqual(['EV-1']));
      await waitFor(() =>
        expect(backend.moves.map(({ body }) => body.target)).toEqual(['IN_PROGRESS']),
      );
    });

    it('ignores a drop on a column the lifecycle does not allow', async () => {
      const backend = serve([boardTicket(1, 'NEW')]);
      renderApp('/kanban');
      await dragWithMouse('EV-1', 5 * COLUMN_WIDTH + 50); // Reopened
      expect(cardsIn('New')).toEqual(['EV-1']);
      expect(backend.moves).toEqual([]);
    });

    it('asks for the summary when dropped on Resolved', async () => {
      const backend = serve([boardTicket(1, 'NEW')]);
      renderApp('/kanban');
      await dragWithMouse('EV-1', 4 * COLUMN_WIDTH + 50);
      expect(await screen.findByRole('dialog', { name: 'Resolve EV-1' })).toBeInTheDocument();
      expect(cardsIn('New')).toEqual(['EV-1']);
      expect(backend.moves).toEqual([]);
    });
  });

  describe('states', () => {
    it('shows an error with retry when the board cannot be loaded', async () => {
      const user = userEvent.setup();
      serve([boardTicket(1, 'NEW')]);
      server.use(rest.get(api('/tickets'), () => problem(403, 'Not allowed.'), { once: true }));
      renderApp('/kanban');
      expect(await screen.findByText('Could not load the board')).toBeInTheDocument();
      expect(screen.getByText('Not allowed.')).toBeInTheDocument();
      await user.click(screen.getByRole('button', { name: 'Try again' }));
      expect(await card('EV-1')).toBeInTheDocument();
    });

    it('keeps the card usable when its SLA fails, with a retry', async () => {
      const user = userEvent.setup();
      serve([boardTicket(1, 'NEW')]);
      let failing = true;
      server.use(
        rest.get(api('/tickets/:id/sla'), ({ params }) =>
          failing
            ? problem(404, 'No such ticket.')
            : HttpResponse.json(ticketSla(String(params.id), {})),
        ),
      );
      renderApp('/kanban');
      const retry = await screen.findByRole('button', { name: 'Retry loading the SLA of EV-1' });
      failing = false;
      await user.click(retry);
      expect(await screen.findByText('Within SLA')).toBeInTheDocument();
    });

    it('tells an empty board from filters that match nothing', async () => {
      const user = userEvent.setup();
      serve([]);
      renderApp('/kanban');
      expect(await screen.findByText('No tickets yet')).toBeInTheDocument();
      await user.click(screen.getByRole('checkbox', { name: 'P1 Critical' }));
      expect(await screen.findByText('No tickets match these filters')).toBeInTheDocument();
    });

    it.each(THEMES)('has no axe violations in the %s theme', async (theme) => {
      document.documentElement.dataset.theme = theme;
      serve([boardTicket(1, 'NEW'), boardTicket(2, 'RESOLVED')], {
        [boardTicketId(1)]: { state: 'CRITICAL' },
      });
      renderApp('/kanban');
      await screen.findByRole('timer');
      expect(await axeViolations(document.body)).toEqual([]);
      delete document.documentElement.dataset.theme;
    });
  });
});
