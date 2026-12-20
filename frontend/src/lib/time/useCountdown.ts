import { useEffect, useRef, useState } from 'react';
import { countdownAt, type CountdownSnapshot, type CountdownValue } from './countdown';

/**
 * Ticks a {@link CountdownSnapshot} once per second (react-typescript skill: countdowns via
 * `useCountdown`). The timer runs only while the value can change: a clock that is stopped with
 * no transition ahead (paused, resolved, no working time scheduled) never re-renders.
 * `onTransition` is called once when the next working transition passes, so the caller can
 * refetch the following one.
 */
export function useCountdown(
  snapshot: CountdownSnapshot | null,
  onTransition?: () => void,
): CountdownValue | null {
  const [now, setNow] = useState(() => Date.now());
  const onTransitionRef = useRef(onTransition);
  useEffect(() => {
    onTransitionRef.current = onTransition;
  });

  const value = snapshot === null ? null : countdownAt(snapshot, now);
  const transitionAhead =
    snapshot !== null && snapshot.nextTransitionAt !== null && value?.transitionPassed === false;
  const needsTimer = value?.ticking === true || transitionAhead;

  useEffect(() => {
    if (!needsTimer) return undefined;
    const id = window.setInterval(() => setNow(Date.now()), 1000);
    return () => window.clearInterval(id);
  }, [needsTimer]);

  const passed = value?.transitionPassed === true;
  useEffect(() => {
    if (passed) onTransitionRef.current?.();
  }, [passed]);

  return value;
}
