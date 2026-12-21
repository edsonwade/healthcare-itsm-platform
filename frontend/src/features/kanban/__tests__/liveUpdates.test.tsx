import { screen, waitFor, within } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import '@/features/kanban/pages/KanbanPage';
import { eventTicketId } from '@/features/kanban/useKanbanLiveUpdates';
import { boardTicket, boardTicketId, kanbanApi, streamApi } from '@/test/msw/kanbanHandlers';
import { server } from '@/test/msw/server';
import { renderApp } from '@/test/renderApp';

const cardsIn = (name: string) =>
  within(screen.getByRole('region', { name }))
    .queryAllByRole('article')
    .map((card) => card.getAttribute('aria-label')?.split(' ')[0]);

function serve() {
  const backend = kanbanApi([boardTicket(1, 'NEW'), boardTicket(2, 'TO_DO')]);
  const stream = streamApi();
  server.use(...backend.handlers, stream.handler);
  return { backend, stream };
}

describe('Kanban live updates (TASK-030)', () => {
  it('shows that the board is live once the stream is open', async () => {
    serve();
    renderApp('/kanban');
    await waitFor(() => expect(screen.getByText('Live')).toBeInTheDocument());
  });

  it('moves a card when another tab changes its status', async () => {
    const { backend, stream } = serve();
    renderApp('/kanban');
    await screen.findByRole('article', { name: /^EV-1 / });
    await waitFor(() => expect(stream.openStreams).toBe(1));

    const id = boardTicketId(1);
    const ticket = backend.store.get(id);
    if (ticket === undefined) throw new Error('fixture missing');
    backend.store.set(id, { ...ticket, status: 'IN_PROGRESS', version: 2 });
    stream.send('ticket.status-changed', { ticketId: id, from: 'NEW', to: 'IN_PROGRESS' });

    await waitFor(() => expect(cardsIn('In progress')).toEqual(['EV-1']));
    expect(cardsIn('New')).toEqual([]);
  });

  it('shows a ticket registered elsewhere', async () => {
    const { backend, stream } = serve();
    renderApp('/kanban');
    await screen.findByRole('article', { name: /^EV-1 / });
    await waitFor(() => expect(stream.openStreams).toBe(1));

    backend.store.set(boardTicketId(3), boardTicket(3, 'NEW'));
    stream.send('ticket.created', { ticketId: boardTicketId(3) });

    await waitFor(() => expect(cardsIn('New')).toEqual(['EV-1', 'EV-3']));
  });

  it('ignores events that are not about tickets', async () => {
    const { backend, stream } = serve();
    renderApp('/kanban');
    await screen.findByRole('article', { name: /^EV-1 / });
    await waitFor(() => expect(stream.openStreams).toBe(1));
    const reads = backend.listRequests.length;

    stream.send('heartbeat', {});
    stream.send('ticket.updated', { ticketId: boardTicketId(2) });

    await waitFor(() => expect(backend.listRequests.length).toBeGreaterThan(reads));
    const afterTicketEvent = backend.listRequests.length;
    stream.send('heartbeat', {});
    await new Promise((resolve) => setTimeout(resolve, 50));
    expect(backend.listRequests.length).toBe(afterTicketEvent);
  });

  it('reads the ticket id only from well-formed event data', () => {
    const event = (data: string) => ({ type: 'ticket.updated', data, id: '1' });
    expect(eventTicketId(event('{"ticketId":"abc"}'))).toBe('abc');
    expect(eventTicketId(event('{"ticketId":7}'))).toBeUndefined();
    expect(eventTicketId(event('not json'))).toBeUndefined();
    expect(eventTicketId(event('null'))).toBeUndefined();
  });
});
