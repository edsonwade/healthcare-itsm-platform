import { describe, expect, it } from 'vitest';
import { countdownAt, type CountdownSnapshot } from '../countdown';
import { formatCountdown, formatDuration, toHoursMinutes } from '../duration';

const SERVER = '2026-12-21T17:59:00Z';
const serverMs = Date.parse(SERVER);
/** The client clock runs 5 minutes behind the server. */
const RECEIVED = serverMs - 5 * 60_000;

const snapshot = (overrides: Partial<CountdownSnapshot>): CountdownSnapshot => ({
  remainingSeconds: 3_600,
  serverTime: SERVER,
  receivedAt: RECEIVED,
  running: true,
  nextTransitionAt: null,
  ...overrides,
});

describe('countdownAt', () => {
  it('counts down in CALENDAR mode, corrected by the client/server offset', () => {
    const value = countdownAt(snapshot({}), RECEIVED + 90_000);
    expect(value).toEqual({ remainingSeconds: 3_510, ticking: true, transitionPassed: false });
  });

  it('never counts the time before the snapshot arrived (client clock going back)', () => {
    expect(countdownAt(snapshot({}), RECEIVED - 10_000).remainingSeconds).toBe(3_600);
  });

  it('keeps counting past zero: negative is the overdue time', () => {
    expect(
      countdownAt(snapshot({ remainingSeconds: 10 }), RECEIVED + 25_000).remainingSeconds,
    ).toBe(-15);
  });

  it('BUSINESS: a running clock stops at the end of the working window', () => {
    const running = snapshot({ nextTransitionAt: '2026-12-21T18:00:00Z' });
    expect(countdownAt(running, RECEIVED + 59_000)).toEqual({
      remainingSeconds: 3_541,
      ticking: true,
      transitionPassed: false,
    });
    // 18:00 passed: 60 s were counted, then the clock holds all evening.
    expect(countdownAt(running, RECEIVED + 60_000)).toEqual({
      remainingSeconds: 3_540,
      ticking: false,
      transitionPassed: true,
    });
    expect(countdownAt(running, RECEIVED + 4 * 3_600_000).remainingSeconds).toBe(3_540);
  });

  it('BUSINESS: a stopped clock holds until the next window starts, then counts', () => {
    const stopped = snapshot({ running: false, nextTransitionAt: '2026-12-22T09:00:00Z' });
    const untilNine = Date.parse('2026-12-22T09:00:00Z') - serverMs;
    expect(countdownAt(stopped, RECEIVED + untilNine - 1_000)).toEqual({
      remainingSeconds: 3_600,
      ticking: false,
      transitionPassed: false,
    });
    expect(countdownAt(stopped, RECEIVED + untilNine + 30_000)).toEqual({
      remainingSeconds: 3_570,
      ticking: true,
      transitionPassed: true,
    });
  });

  it('a stopped clock with no transition (paused, no working time) never moves', () => {
    const frozen = snapshot({ running: false, nextTransitionAt: null });
    expect(countdownAt(frozen, RECEIVED + 86_400_000)).toEqual({
      remainingSeconds: 3_600,
      ticking: false,
      transitionPassed: false,
    });
  });
});

describe('duration formatting', () => {
  it('formats durations as 2d 03h 15m', () => {
    expect(formatDuration(2 * 86_400 + 3 * 3_600 + 15 * 60 + 59)).toBe('2d 03h 15m');
    expect(formatDuration(3 * 3_600 + 5 * 60)).toBe('3h 05m');
    expect(formatDuration(59)).toBe('0m');
    expect(formatDuration(-90 * 60)).toBe('1h 30m');
  });

  it('shows seconds only under one hour in a countdown', () => {
    expect(formatCountdown(3_600)).toBe('1h 00m');
    expect(formatCountdown(3_599)).toBe('59m 59s');
    expect(formatCountdown(65)).toBe('1m 05s');
    expect(formatCountdown(-42)).toBe('42s');
  });

  it('splits seconds into hours and minutes', () => {
    expect(toHoursMinutes(90_000)).toEqual({ hours: 25, minutes: 0 });
    expect(toHoursMinutes(5_400 + 59)).toEqual({ hours: 1, minutes: 30 });
    expect(toHoursMinutes(-5)).toEqual({ hours: 0, minutes: 0 });
  });
});
