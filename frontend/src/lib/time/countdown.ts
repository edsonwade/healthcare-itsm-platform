/*
 * Live SLA countdown without recalculating the calendar (SLA_ARCHITECTURE.md §6).
 *
 * The server gives, at `serverTime`: the remaining seconds, whether the clock is counting
 * (`clockRunning`) and, in BUSINESS mode, `nextWorkingTransitionAt` — where a running clock stops
 * or a stopped one resumes. The client estimates the server's "now" from its own clock (corrected
 * by the offset seen when the response arrived) and ticks:
 * - running: remaining falls by the elapsed seconds, up to the transition, then holds;
 * - not running: remaining holds until the transition, then falls.
 * Beyond the transition the next one is unknown, so the caller refetches there
 * (`transitionPassed`); CALENDAR mode has no transition and simply runs.
 */

export type CountdownSnapshot = {
  /** Target minus consumed at `serverTime`, negative = overdue. */
  remainingSeconds: number;
  /** Server instant the snapshot was computed at (ISO-8601). */
  serverTime: string;
  /** Client `Date.now()` when the snapshot arrived; corrects the client/server clock offset. */
  receivedAt: number;
  /** The clock was consuming SLA time at `serverTime`. */
  running: boolean;
  /** Where a BUSINESS clock next stops (running) or resumes (not running); null otherwise. */
  nextTransitionAt: string | null;
};

export type CountdownValue = {
  remainingSeconds: number;
  /** The clock is counting at the estimated server time. */
  ticking: boolean;
  /** The estimated server time passed `nextTransitionAt`: refetch for the next transition. */
  transitionPassed: boolean;
};

/** The countdown at client time `clientNow` (ms since the epoch). */
export function countdownAt(snapshot: CountdownSnapshot, clientNow: number): CountdownValue {
  const serverStart = Date.parse(snapshot.serverTime);
  // Estimated server "now": the server instant plus what the client clock has run since then.
  const serverNow = serverStart + Math.max(0, clientNow - snapshot.receivedAt);
  const transition =
    snapshot.nextTransitionAt === null ? null : Date.parse(snapshot.nextTransitionAt);
  const passedAt = transition !== null && serverNow >= transition ? transition : null;

  let countedMs: number;
  if (snapshot.running) {
    countedMs = passedAt !== null ? Math.max(0, passedAt - serverStart) : serverNow - serverStart;
  } else {
    countedMs = passedAt !== null ? serverNow - passedAt : 0;
  }
  const passed = passedAt !== null;
  return {
    remainingSeconds: snapshot.remainingSeconds - Math.floor(countedMs / 1000),
    // A running clock stops at the transition; a stopped one resumes there.
    ticking: snapshot.running !== passed,
    transitionPassed: passed,
  };
}
