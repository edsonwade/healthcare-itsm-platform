import type { ResolutionCycle } from './types';

/**
 * The cycle's duration at `now` (epoch ms). A closed cycle is fixed. An open one was measured by
 * the server and received at `receivedAt`; the time passed since then is added locally, so clock
 * skew between browser and server does not matter.
 */
export function cycleDuration(
  cycle: Pick<ResolutionCycle, 'open' | 'durationSeconds'>,
  receivedAt: number,
  now: number,
): number {
  if (!cycle.open) return cycle.durationSeconds;
  return cycle.durationSeconds + Math.max(0, Math.floor((now - receivedAt) / 1_000));
}
