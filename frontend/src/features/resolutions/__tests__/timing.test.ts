import { describe, expect, it } from 'vitest';
import { cycleDuration } from '../timing';

describe('cycleDuration', () => {
  const receivedAt = 1_000_000;

  it('keeps a closed cycle fixed', () => {
    expect(
      cycleDuration({ open: false, durationSeconds: 60 }, receivedAt, receivedAt + 9_000),
    ).toBe(60);
  });

  it('grows an open cycle by the time since it was received', () => {
    expect(cycleDuration({ open: true, durationSeconds: 60 }, receivedAt, receivedAt + 9_999)).toBe(
      69,
    );
  });

  it('never goes back when the clock reading is older than the data', () => {
    expect(cycleDuration({ open: true, durationSeconds: 60 }, receivedAt, receivedAt - 5_000)).toBe(
      60,
    );
  });
});
