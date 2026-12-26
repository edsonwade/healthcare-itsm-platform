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
import { tr } from '@/lib/i18n';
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

/** Striped bar of the hero card: how much of the total is resolved, also written as text. */
function ResolvedProgress({ tickets }: { tickets: DashboardResponse['tickets'] }) {
  const share = tickets.total === 0 ? 0 : (tickets.resolved / tickets.total) * 100;
  return (
    <dd className="flex flex-col gap-3">
      <div aria-hidden="true" className="h-4 overflow-hidden rounded-full bg-white/20">
        <div
          className="h-full rounded-full bg-[repeating-linear-gradient(120deg,white_0_14px,rgb(255_255_255/0.6)_14px_28px)]"
          // Dynamic value: the bar length is data (react-typescript skill allows it).
          style={{ width: `${share}%` }}
        />
      </div>
      <span className="text-sm">{`${tickets.resolved} of ${tickets.total} resolved`}</span>
    </dd>
  );
}

export type KpiCardsProps = { data: DashboardResponse };

/** Doc §3.1 headline figures as a description list (label → value). */
export function KpiCards({ data }: KpiCardsProps) {
  return (
    <dl className="grid grid-cols-2 gap-4 md:grid-cols-3 xl:grid-cols-6 xl:gap-6">
      {kpisOf(data).map(({ label, value, icon: Icon, hint, tone }, index) => {
        // The first figure is the large coloured card of the reference.
        const hero = index === 0;
        return (
          <div
            key={label}
            className={cn(
              'flex flex-col gap-1',
              hero
                ? 'hero-panel col-span-full justify-center gap-3 p-8 xl:col-span-3 xl:row-span-3'
                : 'glass-panel p-5',
            )}
          >
            <dt
              className={cn(
                'flex items-center gap-1.5 font-medium',
                hero ? 'text-lg' : 'text-xs text-muted-foreground',
              )}
            >
              <Icon aria-hidden="true" className={cn('size-4', tone)} />
              {tr(label)}
            </dt>
            <dd
              className={cn(
                'font-display font-light tabular-nums',
                hero ? 'text-5xl' : cn('text-2xl text-foreground', tone),
              )}
            >
              {value}
            </dd>
            {hint !== undefined ? (
              <dd className={cn('text-xs tabular-nums', !hero && 'text-muted-foreground')}>
                {hint}
              </dd>
            ) : null}
            {hero ? <ResolvedProgress tickets={data.tickets} /> : null}
          </div>
        );
      })}
    </dl>
  );
}
