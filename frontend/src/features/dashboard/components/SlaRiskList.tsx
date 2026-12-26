import { ShieldCheck } from 'lucide-react';
import { Link } from 'react-router';
import { EmptyState, PriorityBadge, SlaStateBadge } from '@/components/common';
import { tr } from '@/lib/i18n';
import { formatDateTime, formatDuration } from '../format';
import type { SlaRisk } from '../types';

export type SlaRiskListProps = {
  risks: SlaRisk[];
  timeZone: string;
  /** Current time in ms, injected so the overdue text is testable. */
  now: number;
};

/** Open tickets approaching, critical or breached, earliest deadline first (at most 10). */
export function SlaRiskList({ risks, timeZone, now }: SlaRiskListProps) {
  return (
    <section aria-labelledby="sla-risk-heading" className="glass-panel flex flex-col gap-3 p-4">
      <h2 id="sla-risk-heading" className="font-display text-xl font-light text-foreground">
        {tr('SLA risk')}
      </h2>
      {risks.length === 0 ? (
        <EmptyState
          icon={ShieldCheck}
          title="No ticket at risk"
          description="No open ticket is approaching or past its SLA deadline."
          className="py-6"
        />
      ) : (
        <ul className="flex flex-col divide-y divide-border">
          {risks.map((risk) => {
            const deadline = risk.deadlineAt === null ? null : Date.parse(risk.deadlineAt);
            const overdue =
              risk.slaState === 'BREACHED' && deadline !== null && deadline < now
                ? formatDuration((now - deadline) / 1000)
                : undefined;
            return (
              <li key={risk.ticketId} className="flex flex-col gap-1.5 py-2.5 first:pt-0 last:pb-0">
                <div className="flex flex-wrap items-center gap-2">
                  <Link
                    to={`/tickets/${risk.ticketId}`}
                    className="font-mono text-sm text-foreground underline-offset-4 hover:underline focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring"
                  >
                    {risk.easyvistaReference}
                  </Link>
                  <PriorityBadge priority={risk.priority} />
                  <SlaStateBadge
                    state={risk.slaState}
                    {...(overdue !== undefined ? { overdue } : {})}
                  />
                </div>
                <p className="truncate text-sm text-foreground" title={risk.subject}>
                  {risk.subject}
                </p>
                {deadline !== null ? (
                  <p className="text-xs tabular-nums text-muted-foreground">
                    Deadline{' '}
                    <time dateTime={risk.deadlineAt ?? undefined}>
                      {formatDateTime(risk.deadlineAt ?? '', timeZone)}
                    </time>
                  </p>
                ) : null}
              </li>
            );
          })}
        </ul>
      )}
    </section>
  );
}
