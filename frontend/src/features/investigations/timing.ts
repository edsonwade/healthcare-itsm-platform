import { useEffect, useState } from 'react';
import type { Investigation } from './types';

export type LiveTimes = {
  /** Working time: the sum of the sessions, growing while any session runs. */
  activeSeconds: number;
  /** Wall-clock time since the first session, growing until the investigation is completed. */
  elapsedSeconds: number;
};

/**
 * The investigation's times at `now`. The server measured them at its own `serverTime`, which the
 * client received at `receivedAt` (epoch ms); the time passed since then is added locally, so
 * clock skew between browser and server does not matter. Each running session adds its share to
 * the active time; elapsed time grows only while the investigation is open and has started.
 */
export function liveTimes(
  investigation: Investigation,
  receivedAt: number,
  now: number,
): LiveTimes {
  const delta = Math.max(0, Math.floor((now - receivedAt) / 1_000));
  const runningSessions = investigation.sessions.filter((session) => session.running).length;
  const elapsedRuns = investigation.status === 'OPEN' && investigation.startedAt !== null;
  return {
    activeSeconds: investigation.activeSeconds + runningSessions * delta,
    elapsedSeconds: investigation.elapsedSeconds + (elapsedRuns ? delta : 0),
  };
}

/**
 * The current time, refreshed every `intervalMs` while `enabled` (a stopped timer does not tick).
 * A `now` older than fresh data is harmless: {@link liveTimes} never adds a negative delta.
 */
export function useTicker(enabled: boolean, intervalMs = 1_000): number {
  const [now, setNow] = useState(() => Date.now());
  useEffect(() => {
    if (!enabled) return undefined;
    const id = window.setInterval(() => setNow(Date.now()), intervalMs);
    return () => window.clearInterval(id);
  }, [enabled, intervalMs]);
  return now;
}
