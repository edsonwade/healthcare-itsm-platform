import { LineChart as LineChartIcon } from 'lucide-react';
import {
  CartesianGrid,
  Legend,
  Line,
  LineChart,
  ReferenceDot,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import { EmptyState } from '@/components/common';
import { tr } from '@/lib/i18n';
import { formatDuration, formatMonth, formatPercent, formatPeriod } from '../format';
import type { MonthlyActivity, TrendPoint } from '../types';
import { ChartFigure } from './ChartFigure';

/*
 * Thin line charts on faint grids with the latest point highlighted (ADR-018, Recharts only).
 * Colors are theme tokens; series differ by dash pattern too, never by color alone.
 */
const BRAND = 'rgb(var(--brand))';
const INK = 'rgb(var(--foreground))';
const MUTED = 'rgb(var(--muted-foreground))';
const GRID = 'rgb(var(--border) / 0.5)';
const AXIS = { fontSize: 16, fill: MUTED };
const TOOLTIP_STYLE = {
  backgroundColor: 'rgb(var(--card))',
  border: '1px solid rgb(var(--border))',
  borderRadius: 12,
  color: INK,
};

export function MonthlyActivityChart({ months }: { months: MonthlyActivity[] }) {
  const data = months.map((m) => ({ ...m, label: formatMonth(m.month) }));
  const received = months.reduce((sum, m) => sum + m.received, 0);
  const resolved = months.reduce((sum, m) => sum + m.resolved, 0);
  const busiest = months.reduce<MonthlyActivity | null>(
    (top, m) => (m.received > (top?.received ?? 0) ? m : top),
    null,
  );
  const summary =
    months.length === 0
      ? 'No month in the selected period.'
      : `${received} received and ${resolved} resolved over ${months.length} month${months.length === 1 ? '' : 's'}` +
        (busiest !== null
          ? `; busiest month ${formatMonth(busiest.month)} with ${busiest.received} received.`
          : '.');
  const last = data.at(-1);

  return (
    <ChartFigure
      title="Monthly activity"
      summary={summary}
      columns={['Month', 'Received', 'Resolved']}
      rows={data.map((m) => [m.label, m.received, m.resolved])}
    >
      <ResponsiveContainer width="100%" height="100%">
        <LineChart data={data} margin={{ top: 8, right: 12, bottom: 0, left: -12 }}>
          <CartesianGrid stroke={GRID} vertical={false} />
          <XAxis dataKey="label" tick={AXIS} tickLine={false} axisLine={{ stroke: GRID }} />
          <YAxis allowDecimals={false} tick={AXIS} tickLine={false} axisLine={false} />
          <Tooltip contentStyle={TOOLTIP_STYLE} />
          <Legend wrapperStyle={{ fontSize: 16 }} />
          <Line
            name="Received"
            dataKey="received"
            type="monotone"
            stroke={BRAND}
            strokeWidth={2.5}
            dot={false}
            isAnimationActive={false}
          />
          <Line
            name="Resolved"
            dataKey="resolved"
            type="monotone"
            stroke={MUTED}
            strokeWidth={1.75}
            strokeDasharray="5 4"
            dot={false}
            isAnimationActive={false}
          />
          {last !== undefined ? (
            <ReferenceDot x={last.label} y={last.received} r={6} fill={BRAND} stroke={INK} />
          ) : null}
        </LineChart>
      </ResponsiveContainer>
    </ChartFigure>
  );
}

export function ResolutionTrendChart({ points }: { points: TrendPoint[] }) {
  if (points.length === 0) {
    return (
      <section aria-labelledby="trend-heading" className="glass-panel flex flex-col gap-3 p-4">
        <h2 id="trend-heading" className="font-display text-xl font-light text-foreground">
          {tr('Resolution performance trend')}
        </h2>
        <EmptyState
          icon={LineChartIcon}
          title="No trend yet"
          description="The trend appears once monthly performance snapshots are computed."
          className="py-6"
        />
      </section>
    );
  }

  const data = points.map((p) => ({ ...p, label: formatPeriod(p.periodStart) }));
  const first = data[0];
  const last = data.at(-1);
  const summary =
    first !== undefined && last !== undefined
      ? `Performance score ${first.overallScore.toFixed(1)} in ${first.label}` +
        (data.length > 1 ? `, ${last.overallScore.toFixed(1)} in ${last.label}.` : '.')
      : '';

  return (
    <ChartFigure
      title="Resolution performance trend"
      summary={summary}
      columns={['Month', 'Score', 'SLA compliance', 'Average resolution', 'Resolved', 'Reopened']}
      rows={data.map((p) => [
        p.label,
        p.overallScore.toFixed(1),
        formatPercent(p.slaCompliancePct),
        p.averageResolutionSeconds === null ? '—' : formatDuration(p.averageResolutionSeconds),
        p.resolvedCount,
        p.reopenedCount,
      ])}
    >
      <ResponsiveContainer width="100%" height="100%">
        <LineChart data={data} margin={{ top: 8, right: 12, bottom: 0, left: -12 }}>
          <CartesianGrid stroke={GRID} vertical={false} />
          <XAxis dataKey="label" tick={AXIS} tickLine={false} axisLine={{ stroke: GRID }} />
          <YAxis domain={[0, 100]} tick={AXIS} tickLine={false} axisLine={false} />
          <Tooltip contentStyle={TOOLTIP_STYLE} />
          <Line
            name="Score"
            dataKey="overallScore"
            type="monotone"
            stroke={BRAND}
            strokeWidth={2.5}
            dot={false}
            isAnimationActive={false}
          />
          {last !== undefined ? (
            <ReferenceDot x={last.label} y={last.overallScore} r={6} fill={BRAND} stroke={INK} />
          ) : null}
        </LineChart>
      </ResponsiveContainer>
    </ChartFigure>
  );
}
