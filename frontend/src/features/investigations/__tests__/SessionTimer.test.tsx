import { act, fireEvent, render, screen } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { axeViolations, THEMES } from '@/test/a11y';
import { investigationFixture, sessionFixture } from '@/test/msw/investigationHandlers';
import { SessionTimer, type SessionTimerProps } from '../components/SessionTimer';
import type { Investigation } from '../types';

const NOW = Date.parse('2026-12-21T12:00:00Z');

const running = (): Investigation =>
  investigationFixture({
    running: true,
    sessions: [sessionFixture(), sessionFixture({ id: 's2', running: true, stoppedAt: null })],
  });

function renderTimer(props: Partial<SessionTimerProps> = {}) {
  const onAction = vi.fn();
  render(
    <SessionTimer
      investigation={investigationFixture()}
      receivedAt={NOW}
      mySession="none"
      canAct
      pending={false}
      onAction={onAction}
      {...props}
    />,
  );
  return { onAction };
}

const active = () => screen.getByRole('timer', { name: 'Active working time' });
const elapsed = () => screen.getByRole('timer', { name: 'Elapsed time' });
const tick = (ms: number) =>
  act(() => {
    vi.advanceTimersByTime(ms);
  });

describe('SessionTimer', () => {
  beforeEach(() => {
    vi.useFakeTimers();
    vi.setSystemTime(NOW);
  });

  afterEach(() => {
    vi.useRealTimers();
    delete document.documentElement.dataset.theme;
  });

  it('shows active working time and elapsed time separately', () => {
    renderTimer();
    expect(active()).toHaveTextContent('20m 00s');
    expect(elapsed()).toHaveTextContent('1h 00m');
    expect(screen.getByText('Paused')).toBeInTheDocument();
  });

  it('ticks both while the user works on it, and offers pause and stop', () => {
    const { onAction } = renderTimer({ investigation: running(), mySession: 'here' });
    tick(65_000);
    expect(active()).toHaveTextContent('21m 05s');
    expect(elapsed()).toHaveTextContent('1h 01m');
    expect(screen.getByText('Your session is running')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Pause session' }));
    fireEvent.click(screen.getByRole('button', { name: 'Stop session' }));
    expect(onAction.mock.calls).toEqual([['pause'], ['stop']]);
    expect(screen.queryByRole('button', { name: /Resume|Start/ })).not.toBeInTheDocument();
  });

  it('keeps the active time still while paused; elapsed time goes on', () => {
    const { onAction } = renderTimer();
    tick(120_000);
    expect(active()).toHaveTextContent('20m 00s');
    expect(elapsed()).toHaveTextContent('1h 02m');
    fireEvent.click(screen.getByRole('button', { name: 'Resume session' }));
    expect(onAction).toHaveBeenCalledWith('start');
  });

  it('starts from zero before the first session', () => {
    renderTimer({
      investigation: investigationFixture({
        startedAt: null,
        activeSeconds: 0,
        elapsedSeconds: 0,
        sessions: [],
      }),
    });
    tick(10_000);
    expect(active()).toHaveTextContent('0s');
    expect(elapsed()).toHaveTextContent('0s');
    expect(screen.getByText('Not started')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Start session' })).toBeEnabled();
  });

  it('blocks a second running session of the user, saying why', () => {
    renderTimer({ mySession: 'elsewhere' });
    const resume = screen.getByRole('button', { name: 'Resume session' });
    expect(resume).toBeDisabled();
    expect(resume).toHaveAccessibleDescription(
      'You have a session running on another investigation. Pause or stop it first.',
    );
  });

  it('shows when another analyst is working on it', () => {
    renderTimer({ investigation: running() });
    tick(5_000);
    expect(active()).toHaveTextContent('20m 05s');
    expect(screen.getByText('Another analyst is working on it')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Resume session' })).toBeEnabled();
  });

  it('stops ticking and offers no action once completed', () => {
    renderTimer({
      investigation: investigationFixture({
        status: 'COMPLETED',
        completedAt: '2026-12-15T11:00:00Z',
      }),
    });
    tick(300_000);
    expect(active()).toHaveTextContent('20m 00s');
    expect(elapsed()).toHaveTextContent('1h 00m');
    expect(screen.getByText('Completed')).toBeInTheDocument();
    expect(screen.queryByRole('button')).not.toBeInTheDocument();
  });

  it('is read-only without write access', () => {
    renderTimer({ canAct: false });
    expect(active()).toBeInTheDocument();
    expect(screen.queryByRole('button')).not.toBeInTheDocument();
  });

  it('disables the actions while one is in flight', () => {
    renderTimer({ investigation: running(), mySession: 'here', pending: true });
    expect(screen.getByRole('button', { name: 'Pause session' })).toBeDisabled();
    expect(screen.getByRole('button', { name: 'Stop session' })).toBeDisabled();
  });

  it.each(THEMES)('has no axe violations in the %s theme', async (theme) => {
    vi.useRealTimers();
    document.documentElement.dataset.theme = theme;
    renderTimer({ mySession: 'elsewhere' });
    expect(await axeViolations(document.body)).toEqual([]);
  });
});
