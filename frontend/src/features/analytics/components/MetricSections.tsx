import { useId, type ReactNode } from 'react';
import { PriorityBadge } from '@/components/common';
import { tr } from '@/lib/i18n';
import { duration, percent } from '../format';
import type { PerformanceResponse } from '../types';

type Metric = { label: string; value: string | number; hint?: string };

function MetricSection({
  title,
  metrics,
  children,
}: {
  title: string;
  metrics: Metric[];
  children?: ReactNode;
}) {
  const id = useId();
  return (
    <section aria-labelledby={id} className="glass-panel flex flex-col gap-4 p-4">
      <h2 id={id} className="font-display text-xl font-light text-foreground">
        {tr(title)}
      </h2>
      <dl className="grid grid-cols-2 gap-x-4 gap-y-3 sm:grid-cols-3">
        {metrics.map(({ label, value, hint }) => (
          <div key={label} className="flex flex-col gap-0.5">
            <dt className="text-xs font-medium text-muted-foreground">{tr(label)}</dt>
            <dd className="font-display text-2xl font-light tabular-nums text-foreground">
              {value}
            </dd>
            {hint !== undefined ? (
              <dd className="text-xs text-muted-foreground">{tr(hint)}</dd>
            ) : null}
          </div>
        ))}
      </dl>
      {children}
    </section>
  );
}

export function ResolutionSection({ data }: { data: PerformanceResponse['resolution'] }) {
  return (
    <MetricSection
      title="Resolution"
      metrics={[
        {
          label: 'Tickets resolved',
          value: data.ticketsResolved,
          // A ticket resolved again after a reopening counts once here and twice in the times.
          ...(data.resolutions !== data.ticketsResolved
            ? { hint: `${data.resolutions} resolutions` }
            : {}),
        },
        { label: 'Average time', value: duration(data.averageSeconds) },
        { label: 'Median time', value: duration(data.medianSeconds) },
        { label: 'Fastest', value: duration(data.fastestSeconds) },
        { label: 'Within SLA', value: data.withinSla },
        { label: 'Outside SLA', value: data.outsideSla },
      ]}
    />
  );
}

export function SlaSection({ data }: { data: PerformanceResponse['sla'] }) {
  return (
    <MetricSection
      title="SLA"
      metrics={[
        { label: 'Compliance', value: percent(data.compliancePct) },
        { label: 'Breaches', value: data.breaches, hint: 'In the period, resolved or not' },
        {
          label: 'Average SLA used',
          value: percent(data.averageConsumptionPct),
          hint: '100% is the target',
        },
        { label: 'Near the deadline', value: data.openApproaching, hint: 'Open now' },
        { label: 'Past the deadline', value: data.openBreached, hint: 'Open now' },
      ]}
    >
      {data.byPriority.length > 0 ? (
        <table className="w-full text-left text-sm">
          <caption className="pb-1 text-left text-xs font-medium text-muted-foreground">
            {tr('Compliance by priority')}
          </caption>
          <thead className="text-xs text-muted-foreground">
            <tr>
              <th scope="col" className="py-1 font-medium">
                {tr('Priority')}
              </th>
              <th scope="col" className="py-1 text-right font-medium">
                {tr('Within')}
              </th>
              <th scope="col" className="py-1 text-right font-medium">
                {tr('Outside')}
              </th>
              <th scope="col" className="py-1 text-right font-medium">
                {tr('Compliance')}
              </th>
            </tr>
          </thead>
          <tbody className="divide-y divide-border tabular-nums">
            {data.byPriority.map((row) => (
              <tr key={row.priority}>
                <th scope="row" className="py-1.5 font-normal">
                  <PriorityBadge priority={row.priority} />
                </th>
                <td className="py-1.5 text-right">{row.withinSla}</td>
                <td className="py-1.5 text-right">{row.outsideSla}</td>
                <td className="py-1.5 text-right">{percent(row.compliancePct)}</td>
              </tr>
            ))}
          </tbody>
        </table>
      ) : null}
    </MetricSection>
  );
}

export function QualitySection({ data }: { data: PerformanceResponse['quality'] }) {
  return (
    <MetricSection
      title="Quality"
      metrics={[
        { label: 'Reopened tickets', value: data.reopenedTickets },
        { label: 'Reopened share', value: percent(data.reopenedPct) },
        { label: 'First-time resolution', value: percent(data.firstTimeResolutionPct) },
        {
          label: 'Effectiveness',
          value: percent(data.effectivenessPct),
          hint: 'Resolutions not undone by a reopening',
        },
        {
          label: 'Repeated incidents',
          value: data.repeatedIncidents,
          hint: 'Tickets with the same subject as another',
        },
      ]}
    />
  );
}

export function WorkloadSection({ data }: { data: PerformanceResponse['workload'] }) {
  return (
    <MetricSection
      title="Workload"
      metrics={[
        { label: 'Assigned', value: data.assigned, hint: 'Open now' },
        { label: 'Under investigation', value: data.underInvestigation, hint: 'Now' },
        { label: 'Waiting', value: data.waiting, hint: 'Now' },
      ]}
    />
  );
}
