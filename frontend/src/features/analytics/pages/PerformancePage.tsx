import { Lock } from 'lucide-react';
import { lazy, Suspense, useMemo } from 'react';
import { useSearchParams } from 'react-router';
import { EmptyState, ErrorState, LoadingSkeleton, PageHeader } from '@/components/common';
import { useCategories } from '@/features/tickets/api';
import { isApiError } from '@/lib/api/apiError';
import { tr } from '@/lib/i18n';
import { useCanReadPerformance, usePerformance, useTrends } from '../api';
import {
  QualitySection,
  ResolutionSection,
  SlaSection,
  WorkloadSection,
} from '../components/MetricSections';
import { PerformanceFiltersBar } from '../components/PerformanceFiltersBar';
import { ScoreBreakdown } from '../components/ScoreBreakdown';
import { formatDay } from '../format';
import { filtersToParams, isRangeValid, parseFilters } from '../schemas';
import type { PerformanceFilters } from '../types';

// Recharts is most of this page's weight: the charts load in their own chunk, after the figures.
const TrendCharts = lazy(async () => ({
  default: (await import('../components/TrendCharts')).TrendCharts,
}));
const ResolvedVolumeChart = lazy(async () => ({
  default: (await import('../components/TrendCharts')).ResolvedVolumeChart,
}));

const chartFallback = (
  <LoadingSkeleton rows={5} label="Loading chart…" className="glass-panel p-4" />
);

const errorText = (error: Error) =>
  isApiError(error) ? (error.detail ?? error.title) : error.message;

/** Performance & Productivity (Doc §3.11, §3.12): how the work went, why, and where it is heading. */
export function PerformancePage() {
  const canRead = useCanReadPerformance();
  return (
    <div className="flex flex-col gap-6 pt-3">
      <PageHeader
        title="Performance & productivity"
        description="Resolution, SLA, quality and workload, the score they add up to, and its trend."
      />
      {canRead ? (
        <Performance />
      ) : (
        <EmptyState
          icon={Lock}
          title="Not available to viewers"
          description="Performance figures are shown to the owner and, for their own work, to analysts."
        />
      )}
    </div>
  );
}

function Performance() {
  const [params, setParams] = useSearchParams();
  const filters = useMemo(() => parseFilters(params), [params]);
  const categories = useCategories();

  return (
    <>
      <PerformanceFiltersBar
        filters={filters}
        categories={categories.data}
        onChange={(next) => setParams(filtersToParams(next), { replace: true })}
      />
      {/* An inverted range is reported by the filter bar; no request is sent. */}
      {isRangeValid(filters) ? (
        <>
          <Figures filters={filters} />
          <Trends filters={filters} />
        </>
      ) : null}
    </>
  );
}

function Figures({ filters }: { filters: PerformanceFilters }) {
  const query = usePerformance(filters);

  if (query.isPending) {
    return (
      <div className="grid gap-3 md:grid-cols-2">
        <LoadingSkeleton rows={4} label="Loading performance…" className="glass-panel p-4" />
        <LoadingSkeleton rows={4} className="glass-panel p-4" />
      </div>
    );
  }
  if (query.isError) {
    return (
      <ErrorState
        title="The performance figures could not be loaded"
        description={errorText(query.error)}
        onRetry={() => void query.refetch()}
      />
    );
  }

  const { data } = query;
  const { workload } = data;
  return (
    <div aria-busy={query.isFetching} className="flex flex-col gap-6">
      <p className="text-sm text-muted-foreground">
        Figures from {formatDay(data.from)} to {formatDay(data.to)} ({data.timeZone}).
      </p>
      <ScoreBreakdown score={data.score} />
      <div className="grid gap-6 xl:grid-cols-2">
        <ResolutionSection data={data.resolution} />
        <SlaSection data={data.sla} />
        <QualitySection data={data.quality} />
        <WorkloadSection data={workload} />
      </div>
      <Suspense fallback={chartFallback}>
        <ResolvedVolumeChart
          counts={filters.period === 'WEEK' ? workload.resolvedPerWeek : workload.resolvedPerMonth}
          period={filters.period}
        />
      </Suspense>
    </div>
  );
}

function Trends({ filters }: { filters: PerformanceFilters }) {
  const query = useTrends(filters);
  const narrowed =
    filters.priorities.length > 0 ||
    filters.categoryId !== null ||
    filters.resolutionStatus !== null;

  return (
    <section
      aria-labelledby="trends-heading"
      aria-busy={query.isFetching}
      className="flex flex-col gap-3"
    >
      <div className="flex flex-col gap-1">
        <h2 id="trends-heading" className="font-display text-2xl font-light text-foreground">
          {tr('Trends')}
        </h2>
        <p className="text-sm text-muted-foreground">
          Stored results of {filters.period === 'WEEK' ? 'weeks' : 'months'} that have ended; new
          weights do not change them.
          {filters.from === null && filters.to === null ? ' The last twelve are shown.' : ''}
          {narrowed
            ? ' They cover all tickets: the priority, category and status filters do not apply here.'
            : ''}
        </p>
      </div>
      {query.isPending ? (
        <LoadingSkeleton rows={5} label="Loading trends…" className="glass-panel p-4" />
      ) : query.isError ? (
        <ErrorState
          title="The trends could not be loaded"
          description={errorText(query.error)}
          onRetry={() => void query.refetch()}
        />
      ) : (
        <Suspense fallback={chartFallback}>
          <TrendCharts trends={query.data} />
        </Suspense>
      )}
    </section>
  );
}
