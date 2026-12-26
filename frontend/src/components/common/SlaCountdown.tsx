import { MoonStar } from 'lucide-react';
import { useMemo } from 'react';
import { tr } from '@/lib/i18n';
import { formatCountdown, formatDateTime, useCountdown, type CountdownSnapshot } from '@/lib/time';
import { cn } from '@/lib/utils';
import { SlaStateBadge } from './SlaStateBadge';
import type { SlaState } from './statusMeta';

export type SlaTimingMode = 'CALENDAR' | 'BUSINESS';

export type SlaCountdownProps = {
  state: SlaState;
  /** Target minus consumed at `serverTime`; null when not configured. */
  remainingSeconds: number | null;
  /** WAITING with the pause rule: the clock is frozen. */
  paused: boolean;
  /** The clock was counting at `serverTime` (API `clockRunning`). */
  clockRunning: boolean;
  timingMode: SlaTimingMode | null;
  serverTime: string;
  /** BUSINESS mode: where the clock next stops (running) or resumes (stopped). */
  nextWorkingTransitionAt: string | null;
  /** Client `Date.now()` when the data arrived (React Query `dataUpdatedAt`). */
  receivedAt: number;
  /** Called once the working transition passes, to refetch the next one. */
  onTransition?: () => void;
  /** Zone for the "resumes at" time (the user's profile zone). */
  timeZone?: string;
  /** Link to the SLA settings, shown for NOT_CONFIGURED. */
  settingsHref?: string;
  className?: string;
};

const OPEN_STATES: ReadonlySet<SlaState> = new Set([
  'WITHIN_SLA',
  'APPROACHING',
  'CRITICAL',
  'BREACHED',
]);

/**
 * Live SLA countdown (SLA_ARCHITECTURE.md §6): state badge plus remaining or overdue time that
 * ticks locally. CALENDAR mode always ticks; BUSINESS mode ticks only inside working time and
 * shows "Outside working hours" with the resume time otherwise; a paused clock is frozen and
 * marked with the pause icon. Only the state is announced (`aria-live` on the badge); the ticking
 * time is a `timer` role, which is not live, so screen readers are not flooded every second.
 */
export function SlaCountdown({
  state,
  remainingSeconds,
  paused,
  clockRunning,
  timingMode,
  serverTime,
  nextWorkingTransitionAt,
  receivedAt,
  onTransition,
  timeZone,
  settingsHref,
  className,
}: SlaCountdownProps) {
  const open = OPEN_STATES.has(state) && remainingSeconds !== null && timingMode !== null;

  const snapshot = useMemo<CountdownSnapshot | null>(
    () =>
      open
        ? {
            remainingSeconds,
            serverTime,
            receivedAt,
            running: clockRunning && !paused,
            nextTransitionAt: paused ? null : nextWorkingTransitionAt,
          }
        : null,
    [open, remainingSeconds, serverTime, receivedAt, clockRunning, paused, nextWorkingTransitionAt],
  );
  const value = useCountdown(snapshot, onTransition);

  if (value === null) {
    return (
      <span className={cn('inline-flex items-center gap-2', className)}>
        <SlaStateBadge
          state={state}
          paused={paused}
          announce
          {...(settingsHref !== undefined ? { settingsHref } : {})}
        />
      </span>
    );
  }

  const overdue = value.remainingSeconds < 0;
  const time = formatCountdown(value.remainingSeconds);
  const stoppedOutsideHours = timingMode === 'BUSINESS' && !paused && !value.ticking;
  const resumesAt = stoppedOutsideHours && !value.transitionPassed ? nextWorkingTransitionAt : null;

  return (
    <span
      className={cn('inline-flex flex-wrap items-center gap-2', className)}
      data-ticking={value.ticking}
    >
      <SlaStateBadge
        state={state}
        paused={paused}
        announce
        {...(state === 'BREACHED' && overdue ? { overdue: time } : {})}
      />
      {state === 'BREACHED' && overdue ? null : (
        <span
          role="timer"
          className={cn(
            'font-mono text-xs tabular-nums',
            overdue ? 'font-semibold text-sla-breached' : 'text-foreground',
          )}
        >
          {`${time} ${tr(overdue ? 'overdue' : 'left')}`}
        </span>
      )}
      {stoppedOutsideHours ? (
        <span className="inline-flex items-center gap-1 text-xs text-muted-foreground">
          <MoonStar aria-hidden="true" className="size-3.5 shrink-0" />
          {tr('Outside working hours')}
          {resumesAt !== null ? ` · ${tr('resumes')} ${formatDateTime(resumesAt, timeZone)}` : null}
        </span>
      ) : null}
    </span>
  );
}
