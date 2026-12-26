import { FilterX, PlusCircle } from 'lucide-react';
import { lazy, Suspense, useMemo, type ReactNode } from 'react';
import { Link, useSearchParams } from 'react-router';
import { EmptyState, ErrorState, LoadingSkeleton, PageHeader } from '@/components/common';
import { Button } from '@/components/ui/button';
import { isApiError } from '@/lib/api/apiError';
import { tr } from '@/lib/i18n';
import { useDashboard } from '../api';
import { DashboardFiltersBar } from '../components/DashboardFiltersBar';
import { KpiCards } from '../components/KpiCards';
import { RankedList } from '../components/RankedList';
import { SlaRiskList } from '../components/SlaRiskList';
import { filtersToParams, hasActiveFilters, isRangeValid, parseFilters } from '../schemas';
import type { DashboardFilters, DashboardResponse } from '../types';

/*
 * Recharts is most of this page's weight: the charts load in their own chunk, so the header,
 * filters and figures show at once and the charts follow.
 */
const MonthlyActivityChart = lazy(async () => ({
  default: (await import('../components/charts')).MonthlyActivityChart,
}));
const ResolutionTrendChart = lazy(async () => ({
  default: (await import('../components/charts')).ResolutionTrendChart,
}));

function ChartSlot({ children }: { children: ReactNode }) {
  return (
    <Suspense
      fallback={<LoadingSkeleton rows={5} label="Loading chart…" className="glass-panel p-4" />}
    >
      {children}
    </Suspense>
  );
}

/** Operational dashboard (Doc §3.1): what needs action, SLA risk, and how resolution is going. */
export function DashboardPage() {
  const [params, setParams] = useSearchParams();
  const filters = useMemo(() => parseFilters(params), [params]);
  const query = useDashboard(filters);

  const changeFilters = (next: DashboardFilters) => {
    setParams(filtersToParams(next), { replace: true });
  };

  return (
    <div className="flex flex-col gap-6 pt-3">
      <PageHeader
        title="Dashboard"
        description="Your tickets, SLA risk and resolution performance."
      />
      <DashboardFiltersBar filters={filters} onChange={changeFilters} />
      <DashboardBody
        filters={filters}
        query={query}
        onClearFilters={() => changeFilters({ from: null, to: null, priorities: [] })}
      />
    </div>
  );
}

type DashboardBodyProps = {
  filters: DashboardFilters;
  query: ReturnType<typeof useDashboard>;
  onClearFilters: () => void;
};

function DashboardBody({ filters, query, onClearFilters }: DashboardBodyProps) {
  // An inverted range is reported by the filter bar; no request is sent.
  if (!isRangeValid(filters)) return null;

  if (query.isPending) {
    return (
      <div className="grid gap-3 md:grid-cols-2">
        <LoadingSkeleton rows={4} label="Loading dashboard…" className="glass-panel p-4" />
        <LoadingSkeleton rows={4} className="glass-panel p-4" />
      </div>
    );
  }

  if (query.isError) {
    const error = query.error;
    return (
      <ErrorState
        title="The dashboard could not be loaded"
        description={isApiError(error) ? (error.detail ?? error.title) : error.message}
        onRetry={() => void query.refetch()}
      />
    );
  }

  const data = query.data;
  if (isEmpty(data)) {
    return hasActiveFilters(filters) ? (
      <EmptyState
        icon={FilterX}
        title="Nothing matches these filters"
        description="No ticket was received or resolved for the selected dates and priorities."
        action={
          <Button variant="secondary" size="sm" onClick={onClearFilters}>
            Clear filters
          </Button>
        }
      />
    ) : (
      <EmptyState
        icon={PlusCircle}
        title="No tickets yet"
        description="Register your first EasyVista ticket to see figures here."
        action={
          <Link
            to="/tickets/new"
            className="inline-flex h-8 items-center gap-2 rounded-full bg-primary px-3 text-sm font-medium text-primary-foreground hover:bg-primary/90 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2 focus-visible:ring-offset-background"
          >
            {tr('Register a ticket')}
          </Link>
        }
      />
    );
  }

  return (
    <div aria-busy={query.isFetching} className="flex flex-col gap-6">
      <KpiCards data={data} />
      <div className="grid gap-6 xl:grid-cols-2">
        {/* Overdue time as of when the figures were fetched (refetched on focus/filters). */}
        <SlaRiskList
          risks={data.slaRisks}
          timeZone={data.filters.timeZone}
          now={query.dataUpdatedAt}
        />
        <ChartSlot>
          <MonthlyActivityChart months={data.monthlyActivity} />
        </ChartSlot>
      </div>
      <div className="grid gap-6 xl:grid-cols-3">
        <ChartSlot>
          <ResolutionTrendChart points={data.resolutionTrends} />
        </ChartSlot>
        <RankedList
          title="Most common problems"
          emptyText="No categorized ticket in this period."
          items={data.commonProblems.map((p) => ({
            key: `${p.category}/${p.subcategory ?? ''}`,
            label: p.subcategory === null ? p.category : `${p.category} / ${p.subcategory}`,
            count: p.count,
          }))}
        />
        <RankedList
          title="Most frequent solutions"
          emptyText="No resolution recorded in this period."
          items={data.frequentSolutions.map((s) => ({
            key: s.summary.toLowerCase(),
            label: s.summary,
            count: s.count,
          }))}
        />
      </div>
    </div>
  );
}

function isEmpty(data: DashboardResponse): boolean {
  return data.tickets.total === 0 && data.resolution.count === 0 && data.slaRisks.length === 0;
}
