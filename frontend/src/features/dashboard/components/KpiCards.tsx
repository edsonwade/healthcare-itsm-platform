import {
  CircleCheck,
  Gauge,
  Hourglass,
  ListTodo,
  LoaderCircle,
  RotateCcw,
  ShieldCheck,
  Ticket,
  TimerOff,
  Clock,
  type LucideIcon,
} from 'lucide-react';
import { cn } from '@/lib/utils';
import { formatDuration, formatPercent, formatPeriod } from '../format';
import type { DashboardResponse } from '../types';

type Kpi = {
  label: string;
  value: string;
  icon: LucideIcon;
  hint?: string;
  /** Token class for figures that signal an SLA state (text + icon, never color alone). */
  tone?: string;
};

function kpisOf(data: DashboardResponse): Kpi[] {
  const { tickets, sla, resolution, performanceScore } = data;
  return [
    { label: 'Total tickets', value: String(tickets.total), icon: Ticket },
    { label: 'Investigating', value: String(tickets.investigating), icon: LoaderCircle },
    { label: 'Resolved', value: String(tickets.resolved), icon: CircleCheck },
    { label: 'Reopened', value: String(tickets.reopened), icon: RotateCcw },
    { label: 'Pending action', value: String(tickets.pendingAction), icon: ListTodo },
    {
      label: 'Approaching SLA',
      value: String(sla.approaching),
      icon: Clock,
      hint: `${sla.critical} critical`,
      ...(sla.approaching > 0 ? { tone: 'text-sla-approaching' } : {}),
    },
    {
      label: 'Breached SLA',
      value: String(sla.breached),
      icon: TimerOff,
      ...(sla.breached > 0 ? { tone: 'text-sla-breached' } : {}),
    },
    {
      label: 'Average resolution time',
      value: resolution.averageSeconds === null ? '—' : formatDuration(resolution.averageSeconds),
      icon: Hourglass,
      hint: `${resolution.count} resolution${resolution.count === 1 ? '' : 's'}`,
    },
    {
      label: 'SLA compliance',
      value: formatPercent(sla.compliancePct),
      icon: ShieldCheck,
      hint:
        sla.compliancePct === null
          ? 'No resolution with an SLA'
          : `${sla.resolvedWithinSla} within, ${sla.resolvedOutsideSla} outside`,
    },
    {
      label: 'Performance score',
      value: performanceScore === null ? '—' : performanceScore.overallScore.toFixed(1),
      icon: Gauge,
      hint:
        performanceScore === null
          ? 'Available once monthly snapshots exist'
          : formatPeriod(performanceScore.periodStart),
    },
  ];
}

export type KpiCardsProps = { data: DashboardResponse };

/** Doc §3.1 headline figures as a description list (label → value). */
export function KpiCards({ data }: KpiCardsProps) {
  return (
    <dl className="grid grid-cols-2 gap-3 md:grid-cols-3 xl:grid-cols-5">
      {kpisOf(data).map(({ label, value, icon: Icon, hint, tone }) => (
        <div key={label} className="glass-panel flex flex-col gap-1 p-4">
          <dt className="flex items-center gap-1.5 text-xs font-medium text-muted-foreground">
            <Icon aria-hidden="true" className={cn('size-4', tone)} />
            {label}
          </dt>
          <dd className={cn('font-display text-3xl font-light tabular-nums text-foreground', tone)}>
            {value}
          </dd>
          {hint !== undefined ? (
            <dd className="text-xs tabular-nums text-muted-foreground">{hint}</dd>
          ) : null}
        </div>
      ))}
    </dl>
  );
}
