import { CircleCheck, Pause, Play, Square } from 'lucide-react';
import { useId } from 'react';
import { Button } from '@/components/ui/button';
import { tr } from '@/lib/i18n';
import { formatCountdown } from '@/lib/time';
import { liveTimes, useTicker } from '../timing';
import type { Investigation, SessionAction } from '../types';

/** Where the signed-in user's running session is, relative to this investigation. */
export type MySession = 'here' | 'elsewhere' | 'none';

export type SessionTimerProps = {
  investigation: Investigation;
  /** When the investigation was received from the server (epoch ms; query `dataUpdatedAt`). */
  receivedAt: number;
  mySession: MySession;
  /** OWNER or ANALYST on a ticket that is not archived. */
  canAct: boolean;
  pending: boolean;
  onAction: (action: SessionAction) => void;
};

/**
 * Working-session timer of one investigation (Doc §3.5): active working time (sum of sessions)
 * and elapsed time (since the first session) shown apart, ticking locally every second while
 * they grow, with start/resume, pause and stop for the signed-in user. Ticks are not announced
 * (role `timer` is not live); the session state line is.
 */
export function SessionTimer({
  investigation,
  receivedAt,
  mySession,
  canAct,
  pending,
  onAction,
}: SessionTimerProps) {
  const id = useId();
  const completed = investigation.status === 'COMPLETED';
  const ticking = !completed && (investigation.running || investigation.startedAt !== null);
  const now = useTicker(ticking);
  const times = liveTimes(investigation, receivedAt, now);
  const someoneElse = investigation.running && mySession !== 'here';

  const state = completed
    ? 'Completed'
    : mySession === 'here'
      ? 'Your session is running'
      : someoneElse
        ? 'Another analyst is working on it'
        : investigation.startedAt === null
          ? 'Not started'
          : 'Paused';

  return (
    <section
      aria-label={`Session timer: ${investigation.title}`}
      className="flex flex-col gap-3 rounded-xl border p-3"
    >
      <dl className="grid gap-3 sm:grid-cols-2">
        <div className="flex flex-col gap-0.5">
          <dt id={`${id}-active`} className="text-xs font-medium text-muted-foreground">
            {tr('Active working time')}
          </dt>
          <dd>
            <span
              role="timer"
              aria-labelledby={`${id}-active`}
              className="font-mono text-2xl tabular-nums text-foreground"
            >
              {formatCountdown(times.activeSeconds)}
            </span>
          </dd>
        </div>
        <div className="flex flex-col gap-0.5">
          <dt id={`${id}-elapsed`} className="text-xs font-medium text-muted-foreground">
            {tr('Elapsed time')}
          </dt>
          <dd>
            <span
              role="timer"
              aria-labelledby={`${id}-elapsed`}
              className="font-mono text-2xl tabular-nums text-foreground"
            >
              {formatCountdown(times.elapsedSeconds)}
            </span>
          </dd>
        </div>
      </dl>
      <p aria-live="polite" className="flex items-center gap-1.5 text-sm text-muted-foreground">
        {completed ? (
          <CircleCheck aria-hidden="true" className="size-4" />
        ) : mySession === 'here' || someoneElse ? (
          <Play aria-hidden="true" className="size-4" />
        ) : (
          <Pause aria-hidden="true" className="size-4" />
        )}
        {tr(state)}
      </p>
      {canAct && !completed ? (
        <div className="flex flex-wrap items-center gap-2">
          {mySession === 'here' ? (
            <>
              <Button size="sm" disabled={pending} onClick={() => onAction('pause')}>
                <Pause aria-hidden="true" className="size-4" />
                Pause session
              </Button>
              <Button size="sm" variant="ghost" disabled={pending} onClick={() => onAction('stop')}>
                <Square aria-hidden="true" className="size-4" />
                Stop session
              </Button>
            </>
          ) : (
            <Button
              size="sm"
              disabled={pending || mySession === 'elsewhere'}
              onClick={() => onAction('start')}
              {...(mySession === 'elsewhere' ? { 'aria-describedby': `${id}-elsewhere` } : {})}
            >
              <Play aria-hidden="true" className="size-4" />
              {investigation.startedAt === null ? 'Start session' : 'Resume session'}
            </Button>
          )}
          {mySession === 'elsewhere' ? (
            <p id={`${id}-elsewhere`} className="text-xs text-muted-foreground">
              {tr('You have a session running on another investigation. Pause or stop it first.')}
            </p>
          ) : null}
        </div>
      ) : null}
    </section>
  );
}
