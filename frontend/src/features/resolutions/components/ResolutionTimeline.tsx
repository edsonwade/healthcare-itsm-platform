import { CircleCheck, CircleDot } from 'lucide-react';
import type { ReactNode } from 'react';
import { SlaStateBadge } from '@/components/common';
import { useTicker } from '@/features/investigations/timing';
import { formatDateTime, formatDuration } from '@/lib/time';
import { cycleDuration } from '../timing';
import type { Resolution, ResolutionCycle } from '../types';

/** Durations show minutes, so an open cycle needs no faster refresh. */
const TICK_MS = 30_000;

export type ResolutionTimelineProps = {
  cycles: readonly ResolutionCycle[];
  /** When the cycles were received (query `dataUpdatedAt`), for the open cycle's duration. */
  receivedAt: number;
  timeZone: string;
};

/** The ticket's resolution cycles, oldest first, each with its duration and SLA outcome. */
export function ResolutionTimeline({ cycles, receivedAt, timeZone }: ResolutionTimelineProps) {
  const now = useTicker(
    cycles.some((cycle) => cycle.open),
    TICK_MS,
  );
  return (
    <ol className="flex flex-col gap-4" aria-label="Resolution cycles">
      {cycles.map((cycle) => (
        <li key={cycle.id}>
          <CycleCard
            cycle={cycle}
            durationSeconds={cycleDuration(cycle, receivedAt, now)}
            timeZone={timeZone}
          />
        </li>
      ))}
    </ol>
  );
}

function Term({ label, children }: { label: string; children: ReactNode }) {
  return (
    <div className="flex flex-col gap-0.5">
      <dt className="text-xs font-medium text-muted-foreground">{label}</dt>
      <dd className="text-sm text-foreground">{children}</dd>
    </div>
  );
}

function When({ iso, timeZone }: { iso: string; timeZone: string }) {
  return <time dateTime={iso}>{formatDateTime(iso, timeZone)}</time>;
}

function Duration({ seconds }: { seconds: number }) {
  return <span className="font-mono tabular-nums">{formatDuration(seconds)}</span>;
}

type CycleCardProps = { cycle: ResolutionCycle; durationSeconds: number; timeZone: string };

function CycleCard({ cycle, durationSeconds, timeZone }: CycleCardProps) {
  const headingId = `resolution-cycle-${cycle.id}`;
  const current = cycle.resolutions.find((resolution) => resolution.current);
  const superseded = cycle.resolutions.filter((resolution) => !resolution.current);
  const StateIcon = cycle.open ? CircleDot : CircleCheck;

  return (
    <article aria-labelledby={headingId} className="glass-panel flex flex-col gap-4 p-4">
      <header className="flex flex-wrap items-center gap-2">
        <h2 id={headingId} className="text-base font-medium text-foreground">
          Cycle {cycle.cycleNumber}
        </h2>
        <span className="inline-flex items-center gap-1 rounded-full border px-2 py-0.5 text-xs font-medium text-foreground">
          <StateIcon aria-hidden="true" className="size-3.5" />
          {cycle.open ? 'Open' : 'Closed'}
        </span>
      </header>

      <dl className="grid gap-4 sm:grid-cols-2 lg:grid-cols-5">
        <Term label={cycle.open ? 'Duration so far' : 'Duration'}>
          <Duration seconds={durationSeconds} />
        </Term>
        <Term label="SLA outcome">
          {cycle.slaOutcome !== null ? (
            <SlaStateBadge state={cycle.slaOutcome} />
          ) : (
            <span className="text-muted-foreground">
              {cycle.open ? 'Set when the ticket is resolved' : 'Not recorded'}
            </span>
          )}
        </Term>
        <Term label="SLA time used">
          {current !== undefined && current.businessSeconds !== null ? (
            <Duration seconds={current.businessSeconds} />
          ) : (
            <span className="text-muted-foreground">—</span>
          )}
        </Term>
        <Term label="Opened">
          <When iso={cycle.openedAt} timeZone={timeZone} />
        </Term>
        <Term label="Closed">
          {cycle.closedAt !== null ? (
            <When iso={cycle.closedAt} timeZone={timeZone} />
          ) : (
            <span className="text-muted-foreground">—</span>
          )}
        </Term>
      </dl>

      {cycle.reopenReason !== null ? (
        <p className="whitespace-pre-wrap break-words text-sm">
          <span className="font-medium">Reopened because:</span> {cycle.reopenReason}
        </p>
      ) : null}

      {current !== undefined ? (
        <ResolutionText resolution={current} timeZone={timeZone} />
      ) : (
        <p className="text-sm text-muted-foreground">
          {cycle.open ? 'Not resolved yet.' : 'No resolution was recorded for this cycle.'}
        </p>
      )}

      {superseded.length > 0 ? (
        <details className="text-sm">
          <summary className="w-fit cursor-pointer rounded font-medium text-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring">
            Earlier versions ({superseded.length})
          </summary>
          <ol aria-label="Earlier versions" className="mt-3 flex flex-col gap-4 border-l pl-4">
            {superseded.map((resolution) => (
              <li key={resolution.id}>
                <ResolutionText resolution={resolution} timeZone={timeZone} />
              </li>
            ))}
          </ol>
        </details>
      ) : null}
    </article>
  );
}

function ResolutionText({ resolution, timeZone }: { resolution: Resolution; timeZone: string }) {
  const texts = [
    { label: 'Summary', value: resolution.summary },
    { label: 'Root cause', value: resolution.rootCause },
    { label: 'Solution', value: resolution.solution },
  ].filter(({ value }) => value !== null && value !== '');
  return (
    <div className="flex flex-col gap-3">
      <dl className="flex flex-col gap-3">
        {texts.map(({ label, value }) => (
          <Term key={label} label={label}>
            <span className="whitespace-pre-wrap break-words">{value}</span>
          </Term>
        ))}
      </dl>
      <p className="text-xs text-muted-foreground">
        Resolved by {resolution.resolvedBy} ·{' '}
        <When iso={resolution.resolvedAt} timeZone={timeZone} />
        {resolution.supersedesId !== null ? (
          <>
            {' '}
            · Corrected by {resolution.createdBy} ·{' '}
            <When iso={resolution.createdAt} timeZone={timeZone} />
          </>
        ) : null}
      </p>
    </div>
  );
}
