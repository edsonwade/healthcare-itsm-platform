import { LineChart as LineChartIcon, Minus, TrendingDown, TrendingUp } from 'lucide-react';
import {
  CartesianGrid,
  Legend,
  Line,
  LineChart,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import { EmptyState } from '@/components/common';
import { ChartFigure } from '@/features/dashboard/components/ChartFigure';
import { cn } from '@/lib/utils';
import {
  describeDirection,
  duration,
  NO_VALUE,
  percent,
  periodLabel,
  points,
  trendSlots,
  type Outlook,
  type TrendSlot,
} from '../format';
import type { Direction, PeriodCount, PeriodLength, TrendPoint, TrendsResponse } from '../types';

/*
 * Thin line charts on faint grids (ADR-018, Recharts only), as on the dashboard. Colors are theme
 * tokens; series differ by dash pattern too, never by color alone.
 */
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

type Series = { name: string; values: (number | null)[] };

type LinesProps = {
  labels: string[];
  series: Series[];
  format: (value: number | null) => string;
  /** Fixed scale for figures from 0 to 100, so a small change does not look like a big one. */
  outOf100?: boolean;
  wholeNumbers?: boolean;
  axisWidth?: number;
};

function Lines({ labels, series, format, outOf100, wholeNumbers, axisWidth = 48 }: LinesProps) {
  const data = labels.map((label, index) => ({
    label,
    ...Object.fromEntries(series.map(({ name, values }) => [name, values[index] ?? null])),
  }));
  return (
    <ResponsiveContainer width="100%" height="100%">
      <LineChart data={data} margin={{ top: 8, right: 12, bottom: 0, left: 0 }}>
        <CartesianGrid stroke={GRID} vertical={false} />
        <XAxis dataKey="label" tick={AXIS} tickLine={false} axisLine={{ stroke: GRID }} />
        <YAxis
          domain={outOf100 ? [0, 100] : [0, 'auto']}
          allowDecimals={!wholeNumbers}
          width={axisWidth}
          tick={AXIS}
          tickLine={false}
          axisLine={false}
          tickFormatter={(value: number) => (outOf100 ? String(value) : format(value))}
        />
        <Tooltip
          contentStyle={TOOLTIP_STYLE}
          formatter={(value) => (typeof value === 'number' ? format(value) : NO_VALUE)}
        />
        {series.length > 1 ? <Legend wrapperStyle={{ fontSize: 16 }} /> : null}
        {series.map(({ name }, index) => (
          <Line
            key={name}
            name={name}
            dataKey={name}
            stroke={index === 0 ? INK : MUTED}
            strokeWidth={1.75}
            {...(index === 0 ? {} : { strokeDasharray: '5 4' })}
            // A dot for each period: a value between two gaps would otherwise not be drawn.
            dot={{ r: 2.5, strokeDasharray: '' }}
            isAnimationActive={false}
          />
        ))}
      </LineChart>
    </ResponsiveContainer>
  );
}

const OUTLOOK_CLASS: Record<Outlook, string> = {
  better: 'text-sla-within',
  worse: 'text-sla-breached',
  neutral: 'text-muted-foreground',
};

function directionIcon(direction: Direction) {
  if (direction === 'RISING') return TrendingUp;
  return direction === 'FALLING' ? TrendingDown : Minus;
}

type TrendSeries = {
  name: string;
  direction: Direction;
  value: (point: TrendPoint) => number | null;
};

type TrendChartProps = {
  title: string;
  slots: TrendSlot[];
  series: TrendSeries[];
  format: (value: number | null) => string;
  lowerIsBetter?: boolean;
  outOf100?: boolean;
  axisWidth?: number;
};

/** "Score: 90.0 in Sep 2026, 60.0 in Nov 2026. Falling, a decline." */
function summarize(
  { name, direction, value }: TrendSeries,
  slots: TrendSlot[],
  format: (value: number | null) => string,
  lowerIsBetter: boolean,
): string {
  const measured = slots.flatMap(({ label, point }) => {
    const figure = point === null ? null : value(point);
    return figure === null ? [] : [`${format(figure)} in ${label}`];
  });
  if (measured.length === 0) return `${name}: no data.`;
  const ends = measured.length === 1 ? measured : [measured[0], measured.at(-1)];
  return `${name}: ${ends.join(', ')}. ${describeDirection(direction, lowerIsBetter).text}.`;
}

function TrendChart({
  title,
  slots,
  series,
  format,
  lowerIsBetter = false,
  ...lines
}: TrendChartProps) {
  const labels = slots.map((slot) => slot.label);
  const plotted = series.map(({ name, value }) => ({
    name,
    values: slots.map(({ point }) => (point === null ? null : value(point))),
  }));
  return (
    <ChartFigure
      title={title}
      summary={series.map((item) => summarize(item, slots, format, lowerIsBetter)).join(' ')}
      columns={['Period', ...series.map((item) => item.name)]}
      rows={labels.map((label, index) => [
        label,
        ...plotted.map(({ values }) => format(values[index] ?? null)),
      ])}
    >
      <div className="flex h-full flex-col gap-1">
        {/* The same words are in the summary, which is what assistive technology reads. */}
        <div className="flex flex-wrap gap-x-4 gap-y-1 text-xs font-medium">
          {series.map(({ name, direction }) => {
            const Icon = directionIcon(direction);
            const { outlook } = describeDirection(direction, lowerIsBetter);
            return (
              <span
                key={name}
                data-direction={direction}
                data-outlook={outlook}
                className={cn('inline-flex items-center gap-1', OUTLOOK_CLASS[outlook])}
              >
                <Icon className="size-4" />
                {name}
              </span>
            );
          })}
        </div>
        <div className="min-h-0 flex-1">
          <Lines labels={labels} series={plotted} format={format} {...lines} />
        </div>
      </div>
    </ChartFigure>
  );
}

/** Stored weekly or monthly results and where they are heading (Doc §3.12). */
export function TrendCharts({ trends }: { trends: TrendsResponse }) {
  if (trends.points.length === 0) {
    return (
      <EmptyState
        icon={LineChartIcon}
        title="No trend yet"
        description="Results are stored at night for weeks and months that have ended, once the score weights are published."
      />
    );
  }

  const slots = trendSlots(trends.points, trends.period);
  const { directions } = trends;
  const versions = [...new Set(trends.points.map((point) => point.configVersion))];
  return (
    <div className="flex flex-col gap-3">
      {versions.length > 1 ? (
        <p className="text-sm text-muted-foreground">
          The score weights changed during these periods (versions {versions.join(', ')}), so part
          of a change in the score may come from the weights.
        </p>
      ) : null}
      <div className="grid gap-6 xl:grid-cols-2">
        <TrendChart
          title="Score trend"
          slots={slots}
          format={points}
          outOf100
          series={[
            {
              name: 'Score',
              direction: directions.overallScore,
              value: (point) => point.overallScore,
            },
          ]}
        />
        <TrendChart
          title="SLA trend"
          slots={slots}
          format={percent}
          outOf100
          series={[
            {
              name: 'SLA compliance',
              direction: directions.slaCompliance,
              value: (point) => point.slaCompliancePct,
            },
            {
              // Also falls with breaches nobody has resolved yet, which compliance leaves out.
              name: 'SLA targets met',
              direction: directions.slaComponent,
              value: (point) => point.components.sla,
            },
          ]}
        />
        <TrendChart
          title="Resolution time trend"
          slots={slots}
          format={duration}
          lowerIsBetter
          axisWidth={88}
          series={[
            {
              name: 'Median resolution time',
              direction: directions.resolutionTime,
              value: (point) => point.medianSeconds,
            },
          ]}
        />
        <TrendChart
          title="Reopening trend"
          slots={slots}
          format={percent}
          lowerIsBetter
          outOf100
          series={[
            {
              name: 'Reopened share',
              direction: directions.reopening,
              value: (point) => point.reopenedPct,
            },
          ]}
        />
      </div>
    </div>
  );
}

/** Resolutions of each week or month of the chosen dates, with every filter applied. */
export function ResolvedVolumeChart({
  counts,
  period,
}: {
  counts: PeriodCount[];
  period: PeriodLength;
}) {
  const unit = period === 'WEEK' ? 'week' : 'month';
  const labels = counts.map(({ start }) => periodLabel(start, period));
  const total = counts.reduce((sum, { count }) => sum + count, 0);
  const plural = (count: number, noun: string) => `${count} ${noun}${count === 1 ? '' : 's'}`;
  return (
    <ChartFigure
      title={`Resolved per ${unit}`}
      summary={`${plural(total, 'resolution')} over ${plural(counts.length, unit)}.`}
      columns={[period === 'WEEK' ? 'Week from' : 'Month', 'Resolved']}
      rows={counts.map(({ count }, index) => [labels[index] ?? '', count])}
    >
      <Lines
        labels={labels}
        series={[{ name: 'Resolved', values: counts.map(({ count }) => count) }]}
        format={(value) => (value === null ? NO_VALUE : String(value))}
        wholeNumbers
      />
    </ChartFigure>
  );
}
