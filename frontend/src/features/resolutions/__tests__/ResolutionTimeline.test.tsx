import { act, render, screen, within } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import {
  closedCycleFixture,
  CYCLE_ID_2,
  openCycleFixture,
  resolutionFixture,
  RESOLUTION_ID,
} from '@/test/msw/resolutionHandlers';
import { ResolutionTimeline } from '../components/ResolutionTimeline';
import type { ResolutionCycle, SlaOutcome } from '../types';

const show = (cycles: ResolutionCycle[]) =>
  render(<ResolutionTimeline cycles={cycles} receivedAt={Date.now()} timeZone="UTC" />);

const cycle = (number: number) => screen.getByRole('article', { name: `Cycle ${number}` });

/** The value shown for a term of the cycle's description list. */
const valueOf = (item: HTMLElement, label: string) =>
  within(item).getByText(label, { selector: 'dt' }).nextElementSibling;

describe('ResolutionTimeline', () => {
  afterEach(() => {
    vi.useRealTimers();
  });

  it('shows the duration and SLA outcome of each cycle, in order', () => {
    show([
      closedCycleFixture(),
      closedCycleFixture({
        id: CYCLE_ID_2,
        cycleNumber: 2,
        reopenReason: 'It dropped again.',
        durationSeconds: 184_500,
        slaOutcome: 'RESOLVED_OUTSIDE_SLA',
        resolutions: [
          resolutionFixture({
            id: 'second',
            cycleId: CYCLE_ID_2,
            summary: 'Replaced the gateway.',
            slaOutcome: 'RESOLVED_OUTSIDE_SLA',
          }),
        ],
      }),
    ]);
    const articles = within(screen.getByRole('list', { name: 'Resolution cycles' })).getAllByRole(
      'article',
    );
    expect(articles).toEqual([cycle(1), cycle(2)]);

    expect(valueOf(cycle(1), 'Duration')).toHaveTextContent('3h 05m');
    expect(valueOf(cycle(1), 'SLA outcome')).toHaveTextContent('Resolved within SLA');
    expect(valueOf(cycle(1), 'SLA time used')).toHaveTextContent('2h 30m');
    expect(valueOf(cycle(1), 'Closed')).toHaveTextContent('15 Dec 2026, 12:35');
    expect(within(cycle(1)).getByText('Raised the rekey timer.')).toBeInTheDocument();

    expect(valueOf(cycle(2), 'Duration')).toHaveTextContent('2d 03h 15m');
    expect(valueOf(cycle(2), 'SLA outcome')).toHaveTextContent('Resolved outside SLA');
    expect(within(cycle(2)).getByText('It dropped again.')).toBeInTheDocument();
    expect(within(cycle(2)).getByText('Replaced the gateway.')).toBeInTheDocument();
  });

  it.each<[SlaOutcome, string]>([
    ['RESOLVED_WITHIN_SLA', 'Resolved within SLA'],
    ['RESOLVED_OUTSIDE_SLA', 'Resolved outside SLA'],
    ['NOT_CONFIGURED', 'SLA not configured'],
  ])('labels the outcome %s', (slaOutcome, label) => {
    show([closedCycleFixture({ slaOutcome })]);
    expect(valueOf(cycle(1), 'SLA outcome')).toHaveTextContent(label);
  });

  it('shows no SLA time when no policy applied', () => {
    show([
      closedCycleFixture({
        slaOutcome: 'NOT_CONFIGURED',
        resolutions: [resolutionFixture({ businessSeconds: null, slaOutcome: 'NOT_CONFIGURED' })],
      }),
    ]);
    expect(valueOf(cycle(1), 'SLA time used')).toHaveTextContent('—');
  });

  it('keeps counting the open cycle, whose outcome is still to come', () => {
    vi.useFakeTimers();
    show([openCycleFixture()]);
    expect(valueOf(cycle(1), 'Duration so far')).toHaveTextContent('1h 30m');
    expect(valueOf(cycle(1), 'SLA outcome')).toHaveTextContent('Set when the ticket is resolved');
    expect(within(cycle(1)).getByText('Not resolved yet.')).toBeInTheDocument();

    act(() => {
      vi.advanceTimersByTime(5 * 60_000);
    });
    expect(valueOf(cycle(1), 'Duration so far')).toHaveTextContent('1h 35m');
  });

  it('says so when a closed cycle has no resolution', () => {
    show([closedCycleFixture({ slaOutcome: null, resolutions: [] })]);
    expect(valueOf(cycle(1), 'SLA outcome')).toHaveTextContent('Not recorded');
    expect(
      within(cycle(1)).getByText('No resolution was recorded for this cycle.'),
    ).toBeInTheDocument();
  });

  it('shows the correction in force and keeps the corrected version apart', () => {
    show([
      closedCycleFixture({
        resolutions: [
          resolutionFixture({ current: false, supersededById: 'correction' }),
          resolutionFixture({
            id: 'correction',
            supersedesId: RESOLUTION_ID,
            summary: 'Raised the rekey timer to 8 h.',
            rootCause: 'Rekey interval too short.',
            solution: 'New gateway profile.',
            createdBy: 'analyst',
            createdAt: '2026-12-16T08:00:00Z',
          }),
        ],
      }),
    ]);
    const earlier = within(cycle(1)).getByRole('list', { name: 'Earlier versions', hidden: true });
    expect(within(cycle(1)).getByText('Earlier versions (1)')).toBeInTheDocument();
    expect(within(earlier).getByText('Raised the rekey timer.')).toBeInTheDocument();

    const current = within(cycle(1)).getByText('Raised the rekey timer to 8 h.');
    expect(earlier).not.toContainElement(current);
    expect(within(cycle(1)).getByText('Rekey interval too short.')).toBeInTheDocument();
    expect(within(cycle(1)).getByText('New gateway profile.')).toBeInTheDocument();
    expect(within(cycle(1)).getByText(/Corrected by analyst/)).toHaveTextContent(
      '16 Dec 2026, 08:00',
    );
  });
});
