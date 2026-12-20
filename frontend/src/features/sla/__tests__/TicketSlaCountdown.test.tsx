import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen, waitFor } from '@testing-library/react';
import { http as rest, HttpResponse } from 'msw';
import type { ReactNode } from 'react';
import { describe, expect, it } from 'vitest';
import { api, server } from '@/test/msw/server';
import { TicketSlaCountdown } from '../components/TicketSlaCountdown';
import type { SlaTracking, TicketSla } from '../types';

const TICKET = '00000000-0000-4000-8000-0000000000e1';

const tracking = (overrides: Partial<SlaTracking> = {}): SlaTracking => ({
  id: 't1',
  cycleId: 'c1',
  ticketId: TICKET,
  policyId: 'p1',
  state: 'APPROACHING',
  timingMode: 'BUSINESS',
  cycleStartedAt: '2026-12-21T09:00:00Z',
  deadlineAt: '2026-12-22T10:00:00Z',
  responseDeadlineAt: null,
  firstResponseAt: null,
  investigationStartedAt: null,
  resolvedAt: null,
  consumedSeconds: 27_000,
  remainingSeconds: 3_600,
  consumedPct: 88,
  paused: false,
  waitingSeconds: 0,
  breachedAt: null,
  evaluatedAt: null,
  ...overrides,
});

const view = (overrides: Partial<TicketSla> = {}): TicketSla => ({
  ticketId: TICKET,
  serverTime: new Date().toISOString(),
  current: tracking(),
  nextWorkingTransitionAt: new Date(Date.now() + 12 * 3_600_000).toISOString(),
  clockRunning: false,
  previousCycles: [],
  ...overrides,
});

function wrapper({ children }: { children: ReactNode }) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return <QueryClientProvider client={client}>{children}</QueryClientProvider>;
}

describe('TicketSlaCountdown', () => {
  it('reads GET /tickets/{id}/sla and shows the stopped BUSINESS countdown', async () => {
    server.use(rest.get(api(`/tickets/${TICKET}/sla`), () => HttpResponse.json(view())));
    render(<TicketSlaCountdown ticketId={TICKET} timeZone="UTC" />, { wrapper });

    expect(await screen.findByRole('timer')).toHaveTextContent('1h 00m left');
    expect(screen.getByText(/Outside working hours · resumes/)).toBeInTheDocument();
    expect(screen.getByText('Approaching')).toBeInTheDocument();
  });

  it('shows "SLA not configured" with a link to the settings when no cycle started', async () => {
    server.use(
      rest.get(api(`/tickets/${TICKET}/sla`), () =>
        HttpResponse.json(view({ current: null, nextWorkingTransitionAt: null })),
      ),
    );
    render(<TicketSlaCountdown ticketId={TICKET} />, { wrapper });

    expect(await screen.findByRole('link', { name: 'SLA not configured' })).toHaveAttribute(
      'href',
      '/settings/sla/policies',
    );
  });

  it('refetches when the working transition passes', async () => {
    let calls = 0;
    server.use(
      rest.get(api(`/tickets/${TICKET}/sla`), () => {
        calls += 1;
        // First answer: the window already ended (transition in the past).
        return HttpResponse.json(
          calls === 1
            ? view({
                clockRunning: true,
                nextWorkingTransitionAt: new Date(Date.now() - 1_000).toISOString(),
              })
            : view({ current: tracking({ paused: true }), nextWorkingTransitionAt: null }),
        );
      }),
    );
    render(<TicketSlaCountdown ticketId={TICKET} />, { wrapper });

    await waitFor(() => expect(calls).toBe(2));
    expect(await screen.findByText(/\(paused\)/)).toBeInTheDocument();
  });

  it('shows an error state with retry', async () => {
    server.use(
      rest.get(api(`/tickets/${TICKET}/sla`), () =>
        HttpResponse.json(
          { title: 'Not Found', status: 404, detail: 'No such ticket' },
          { status: 404 },
        ),
      ),
    );
    render(<TicketSlaCountdown ticketId={TICKET} />, { wrapper });

    expect(await screen.findByRole('alert')).toHaveTextContent('No such ticket');
  });
});
