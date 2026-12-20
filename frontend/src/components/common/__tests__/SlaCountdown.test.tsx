import { act, render, screen } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { axeViolations, renderInTheme, THEMES } from '@/test/a11y';
import { SlaCountdown, type SlaCountdownProps } from '../SlaCountdown';

/*
 * Fake-timer tests (TASK-028 validation): the client clock is frozen at NOW and advanced by hand;
 * the server snapshot was taken at the same instant.
 */
const NOW = Date.parse('2026-12-21T17:59:00Z');

const props = (overrides: Partial<SlaCountdownProps> = {}): SlaCountdownProps => ({
  state: 'WITHIN_SLA',
  remainingSeconds: 3_600,
  paused: false,
  clockRunning: true,
  timingMode: 'CALENDAR',
  serverTime: new Date(NOW).toISOString(),
  nextWorkingTransitionAt: null,
  receivedAt: NOW,
  timeZone: 'UTC',
  ...overrides,
});

const advance = (ms: number) =>
  act(() => {
    vi.advanceTimersByTime(ms);
  });

const timer = () => screen.getByRole('timer');

beforeEach(() => {
  vi.useFakeTimers({
    toFake: ['setInterval', 'clearInterval', 'setTimeout', 'clearTimeout', 'Date'],
  });
  vi.setSystemTime(NOW);
});

afterEach(() => {
  vi.useRealTimers();
});

describe('SlaCountdown', () => {
  it('ticks every second in CALENDAR mode, with seconds under one hour', () => {
    render(<SlaCountdown {...props()} />);
    expect(timer()).toHaveTextContent('1h 00m left');
    advance(1_000);
    expect(timer()).toHaveTextContent('59m 59s left');
    advance(64_000);
    expect(timer()).toHaveTextContent('58m 55s left');
  });

  it('BUSINESS: stops at the end of working hours and says so', () => {
    const onTransition = vi.fn();
    const { container } = render(
      <SlaCountdown
        {...props({ timingMode: 'BUSINESS', nextWorkingTransitionAt: '2026-12-21T18:00:00Z' })}
        onTransition={onTransition}
      />,
    );
    advance(30_000);
    expect(timer()).toHaveTextContent('59m 30s left');
    expect(container.firstElementChild).toHaveAttribute('data-ticking', 'true');

    advance(30_000); // 18:00
    expect(timer()).toHaveTextContent('59m 00s left');
    expect(screen.getByText(/Outside working hours/)).toBeInTheDocument();
    expect(container.firstElementChild).toHaveAttribute('data-ticking', 'false');
    expect(onTransition).toHaveBeenCalledTimes(1);

    advance(2 * 3_600_000); // the evening: nothing moves
    expect(timer()).toHaveTextContent('59m 00s left');
    expect(onTransition).toHaveBeenCalledTimes(1);
  });

  it('BUSINESS: outside working hours it holds, shows the resume time, then resumes', () => {
    const onTransition = vi.fn();
    render(
      <SlaCountdown
        {...props({
          timingMode: 'BUSINESS',
          clockRunning: false,
          nextWorkingTransitionAt: '2026-12-21T18:00:00Z',
        })}
        onTransition={onTransition}
      />,
    );
    expect(
      screen.getByText(/Outside working hours · resumes 21 Dec 2026, 18:00/),
    ).toBeInTheDocument();
    advance(59_000);
    expect(timer()).toHaveTextContent('1h 00m left');

    advance(1_000 + 5_000); // 18:00:05
    expect(timer()).toHaveTextContent('59m 55s left');
    expect(screen.queryByText(/Outside working hours/)).not.toBeInTheDocument();
    expect(onTransition).toHaveBeenCalledTimes(1);
  });

  it('shows the paused indicator and freezes while paused', () => {
    render(
      <SlaCountdown
        {...props({
          timingMode: 'BUSINESS',
          paused: true,
          clockRunning: false,
          nextWorkingTransitionAt: '2026-12-21T18:00:00Z',
        })}
      />,
    );
    expect(screen.getByText(/Within SLA/)).toHaveTextContent('Within SLA (paused)');
    advance(3 * 3_600_000);
    expect(timer()).toHaveTextContent('1h 00m left');
    // Paused is not "outside working hours".
    expect(screen.queryByText(/Outside working hours/)).not.toBeInTheDocument();
  });

  it('shows the overdue time once the target is passed', () => {
    render(<SlaCountdown {...props({ state: 'CRITICAL', remainingSeconds: 2 })} />);
    advance(5_000);
    expect(timer()).toHaveTextContent('3s overdue');
  });

  it('BREACHED shows the overdue time inside the badge, outside the live region', () => {
    render(<SlaCountdown {...props({ state: 'BREACHED', remainingSeconds: -90 })} />);
    expect(screen.queryByRole('timer')).not.toBeInTheDocument();
    expect(screen.getByText('· 1m 30s overdue')).toBeInTheDocument();
    advance(10_000);
    expect(screen.getByText('· 1m 40s overdue')).toBeInTheDocument();
    const live = document.querySelector('[aria-live="polite"]');
    expect(live).toHaveTextContent(/^Breached$/);
  });

  it('announces only the state: the ticking time is not live', () => {
    render(<SlaCountdown {...props()} />);
    expect(timer().closest('[aria-live]')).toBeNull();
    expect(document.querySelector('[aria-live="polite"]')).toHaveTextContent('Within SLA');
  });

  it('shows no countdown for resolved and not configured cycles', () => {
    const { rerender } = render(
      <SlaCountdown {...props({ state: 'RESOLVED_WITHIN_SLA', remainingSeconds: 100 })} />,
    );
    expect(screen.getByText('Resolved within SLA')).toBeInTheDocument();
    expect(screen.queryByRole('timer')).not.toBeInTheDocument();

    rerender(
      <SlaCountdown
        {...props({ state: 'NOT_CONFIGURED', remainingSeconds: null, timingMode: null })}
        settingsHref="/settings/sla/policies"
      />,
    );
    expect(screen.getByRole('link', { name: 'SLA not configured' })).toHaveAttribute(
      'href',
      '/settings/sla/policies',
    );
  });

  it.each(THEMES)('has no axe violations (%s theme)', async (theme) => {
    vi.useRealTimers();
    const { container } = renderInTheme(
      <SlaCountdown
        {...props({
          timingMode: 'BUSINESS',
          clockRunning: false,
          nextWorkingTransitionAt: '2026-12-22T09:00:00Z',
        })}
      />,
      theme,
    );
    expect(await axeViolations(container)).toEqual([]);
  });
});
