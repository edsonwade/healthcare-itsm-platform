import { Repeat, RotateCcw } from 'lucide-react';
import type { ReactNode } from 'react';
import { Link } from 'react-router';
import { PriorityBadge, SlaStateBadge, StatusBadge } from '@/components/common';
import { textLinkClass } from '@/features/tickets/components/linkStyles';
import { tr } from '@/lib/i18n';
import { cn } from '@/lib/utils';
import type { InvestigationSummary, PreviousCycle, ReopenedTicket, SlaPerformance } from '../types';
import { Duration, Term, When } from './details';

/** From this many reopenings on, the ticket is highlighted. */
const MULTIPLE_REOPENINGS = 2;

type ReopenedTicketCardProps = { ticket: ReopenedTicket; timeZone: string };

/** A reopened ticket: why it came back, and how the cycle before that ended (Doc §3.7). */
export function ReopenedTicketCard({ ticket, timeZone }: ReopenedTicketCardProps) {
  const headingId = `reopened-${ticket.ticketId}`;
  const multiple = ticket.reopenCount >= MULTIPLE_REOPENINGS;
  const { subject, description, errorMessage } = ticket.originalProblem;
  const previous = ticket.previousCycle;

  return (
    <article
      aria-labelledby={headingId}
      className={cn(
        'glass-panel flex flex-col gap-4 p-4',
        multiple && 'border-2 border-foreground',
      )}
    >
      <header className="flex flex-col gap-2">
        <h2 id={headingId} className="break-words text-base font-medium text-foreground">
          <Link to={`/tickets/${ticket.ticketId}`} className={cn(textLinkClass, 'font-mono')}>
            {ticket.easyVistaReference}
          </Link>{' '}
          {subject}
        </h2>
        <div className="flex flex-wrap items-center gap-2">
          <ReopenCount count={ticket.reopenCount} highlighted={multiple} />
          <PriorityBadge priority={ticket.priorityCode} />
          <StatusBadge status={ticket.status} />
        </div>
      </header>

      <dl className="flex flex-col gap-3">
        <Term label="Reopened">
          <When iso={ticket.reopenedAt} timeZone={timeZone} />
        </Term>
        <Term label="Reason for reopening">
          <Text value={ticket.reopenReason} />
        </Term>
      </dl>

      {description !== null || errorMessage !== null ? (
        <details className="text-sm">
          <summary className="w-fit cursor-pointer rounded font-medium text-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring">
            {tr('Original problem')}
          </summary>
          <dl className="mt-3 flex flex-col gap-3 border-l pl-4">
            {description !== null ? (
              <Term label="Description">
                <Text value={description} />
              </Term>
            ) : null}
            {errorMessage !== null ? (
              <Term label="Error message">
                <span className="whitespace-pre-wrap break-words font-mono text-xs">
                  {errorMessage}
                </span>
              </Term>
            ) : null}
          </dl>
        </details>
      ) : null}

      <div className="grid gap-4 border-t pt-4 md:grid-cols-2 xl:grid-cols-4">
        <Section title="Previous SLA performance">
          <SlaFigures sla={previous?.sla ?? null} timeZone={timeZone} />
        </Section>
        <Section title="Previous resolution">
          <ResolutionFigures cycle={previous} timeZone={timeZone} />
        </Section>
        <Section title="Previous investigation">
          <InvestigationFigures investigation={ticket.previousInvestigation} timeZone={timeZone} />
        </Section>
        <Section title="Current investigation">
          <InvestigationFigures investigation={ticket.currentInvestigation} timeZone={timeZone} />
        </Section>
      </div>
    </article>
  );
}

/** Neutral for a single reopening; inverted, with its own icon and wording, from the second on. */
function ReopenCount({ count, highlighted }: { count: number; highlighted: boolean }) {
  const Icon = highlighted ? Repeat : RotateCcw;
  return (
    <span
      className={cn(
        'inline-flex items-center gap-1.5 whitespace-nowrap rounded-full border px-2.5 py-0.5 text-xs',
        highlighted
          ? 'border-foreground bg-foreground font-semibold text-background'
          : 'font-medium text-foreground',
      )}
    >
      <Icon aria-hidden="true" className="size-3.5 shrink-0" />
      {highlighted ? `Multiple reopenings: ${count}` : 'Reopened once'}
    </span>
  );
}

function Section({ title, children }: { title: string; children: ReactNode }) {
  return (
    <section className="flex min-w-0 flex-col gap-2">
      <h3 className="text-sm font-medium text-foreground">{tr(title)}</h3>
      {children}
    </section>
  );
}

function Text({ value }: { value: string | null }) {
  return value !== null && value !== '' ? (
    <span className="whitespace-pre-wrap break-words">{value}</span>
  ) : (
    <Muted>—</Muted>
  );
}

function Muted({ children }: { children: ReactNode }) {
  return <span className="text-sm text-muted-foreground">{children}</span>;
}

function SlaFigures({ sla, timeZone }: { sla: SlaPerformance | null; timeZone: string }) {
  if (sla === null) return <Muted>No SLA was recorded.</Muted>;
  return (
    <>
      <div>
        <SlaStateBadge state={sla.state} />
      </div>
      <dl className="flex flex-col gap-2">
        {sla.targetSeconds !== null ? (
          <>
            <Term label="Time used">
              <Duration seconds={sla.consumedSeconds} /> of <Duration seconds={sla.targetSeconds} />
            </Term>
            {sla.consumedSeconds > sla.targetSeconds ? (
              <Term label="Over target by">
                <Duration seconds={sla.consumedSeconds - sla.targetSeconds} />
              </Term>
            ) : null}
          </>
        ) : null}
        {sla.breachedAt !== null ? (
          <Term label="Breached">
            <When iso={sla.breachedAt} timeZone={timeZone} />
          </Term>
        ) : null}
      </dl>
    </>
  );
}

function ResolutionFigures({ cycle, timeZone }: { cycle: PreviousCycle | null; timeZone: string }) {
  const resolution = cycle?.resolution ?? null;
  if (cycle === null || resolution === null) return <Muted>No resolution was recorded.</Muted>;
  return (
    <>
      <dl className="flex flex-col gap-2">
        <Term label="Summary">
          <Text value={resolution.summary} />
        </Term>
        {resolution.rootCause !== null ? (
          <Term label="Root cause">
            <Text value={resolution.rootCause} />
          </Term>
        ) : null}
        {resolution.solution !== null ? (
          <Term label="Solution">
            <Text value={resolution.solution} />
          </Term>
        ) : null}
        <Term label="Resolved after">
          <Duration seconds={resolution.calendarSeconds} />
        </Term>
      </dl>
      <p className="text-xs text-muted-foreground">
        Cycle {cycle.cycleNumber} · {resolution.resolvedBy} ·{' '}
        <When iso={resolution.resolvedAt} timeZone={timeZone} />
      </p>
    </>
  );
}

function InvestigationFigures({
  investigation,
  timeZone,
}: {
  investigation: InvestigationSummary | null;
  timeZone: string;
}) {
  if (investigation === null) return <Muted>No investigation was recorded.</Muted>;
  const { title, status, findings, rootCause, startedAt, completedAt } = investigation;
  return (
    <>
      <p className="break-words text-sm text-foreground">{title}</p>
      {findings !== null || rootCause !== null ? (
        <dl className="flex flex-col gap-2">
          {findings !== null ? (
            <Term label="Findings">
              <Text value={findings} />
            </Term>
          ) : null}
          {rootCause !== null ? (
            <Term label="Root cause">
              <Text value={rootCause} />
            </Term>
          ) : null}
        </dl>
      ) : null}
      <p className="text-xs text-muted-foreground">
        {status === 'COMPLETED' ? 'Completed' : 'Open, started'} ·{' '}
        <When iso={completedAt ?? startedAt} timeZone={timeZone} />
      </p>
    </>
  );
}
