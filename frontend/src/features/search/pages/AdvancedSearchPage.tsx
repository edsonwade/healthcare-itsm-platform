import { ChevronLeft, ChevronRight, Search, SearchX } from 'lucide-react';
import { useMemo } from 'react';
import { useSearchParams } from 'react-router';
import { EmptyState, ErrorState, LoadingSkeleton, PageHeader } from '@/components/common';
import { Button } from '@/components/ui/button';
import { categoryNames, useCategories, useTags, useUserTimeZone } from '@/features/tickets/api';
import type { PageResponse } from '@/features/tickets/types';
import { isApiError } from '@/lib/api/apiError';
import { tr } from '@/lib/i18n';
import { cn } from '@/lib/utils';
import { useSearch } from '../api';
import { SearchFiltersBar } from '../components/SearchFiltersBar';
import { SearchHitCard } from '../components/SearchHitCard';
import { NoResultsTips, SearchSyntaxTips } from '../components/SearchTips';
import { wantedTerms } from '../highlight';
import {
  clearFilters,
  filtersToParams,
  hasActiveFilters,
  isRangeValid,
  parseFilters,
} from '../schemas';
import type { SearchFilters, SearchHit } from '../types';

/** Advanced search (Doc §3.14) over tickets, investigations, resolutions and articles. */
export function AdvancedSearchPage() {
  const [params, setParams] = useSearchParams();
  const filters = useMemo(() => parseFilters(params), [params]);
  const timeZone = useUserTimeZone();
  const query = useSearch(filters, timeZone);
  const categories = useCategories();
  const tags = useTags();
  const changeFilters = (next: SearchFilters) => setParams(filtersToParams(next));

  const results = () => {
    if (filters.q === '') {
      return (
        <EmptyState
          icon={Search}
          title="What are you looking for?"
          description="One search over tickets, investigations, resolutions and the knowledge base."
          action={<SearchSyntaxTips />}
        />
      );
    }
    // The filters bar says what is wrong with the dates.
    if (!isRangeValid(filters)) return null;
    if (query.isPending) return <LoadingSkeleton rows={6} label="Searching…" />;
    if (query.isError) {
      return (
        <ErrorState
          title="The search failed"
          description={
            isApiError(query.error) ? (query.error.detail ?? query.error.title) : 'Try again.'
          }
          onRetry={() => void query.refetch()}
        />
      );
    }
    return (
      <Results
        page={query.data}
        filters={filters}
        updating={query.isPlaceholderData}
        categories={categoryNames(categories.data)}
        timeZone={timeZone}
        onChange={changeFilters}
      />
    );
  };

  return (
    <div className="flex flex-col gap-6 pt-3">
      <PageHeader title="Search" description="Find what was seen, tried and solved before." />
      <SearchFiltersBar
        filters={filters}
        categories={categories.data}
        tags={tags.data}
        onChange={changeFilters}
      />
      {results()}
    </div>
  );
}

type ResultsProps = {
  page: PageResponse<SearchHit>;
  filters: SearchFilters;
  /** `page` still is the previous search, while the new one loads. */
  updating: boolean;
  categories: Map<string, string>;
  timeZone: string;
  onChange: (next: SearchFilters) => void;
};

function Results({ page, filters, updating, categories, timeZone, onChange }: ResultsProps) {
  const terms = useMemo(() => wantedTerms(filters.q), [filters.q]);
  const total = page.totalElements;

  return (
    <div
      aria-busy={updating}
      className={cn('flex flex-col gap-4 transition-opacity', updating && 'opacity-60')}
    >
      <p role="status" className="text-sm text-muted-foreground">
        {updating
          ? tr('Searching…')
          : `${total.toLocaleString('en')} ${tr(total === 1 ? 'result' : 'results')}`}
      </p>
      {total === 0 ? (
        <EmptyState
          icon={SearchX}
          title="Nothing found"
          action={
            <div className="flex flex-col items-center gap-4">
              <NoResultsTips filters={filters} />
              {hasActiveFilters(filters) ? (
                <Button size="sm" onClick={() => onChange(clearFilters(filters))}>
                  Search without filters
                </Button>
              ) : null}
            </div>
          }
        />
      ) : (
        <>
          {page.content.length > 0 ? (
            <ul aria-label="Results" className="flex flex-col gap-3">
              {page.content.map((hit) => (
                <SearchHitCard
                  key={`${hit.source}-${hit.id}`}
                  hit={hit}
                  terms={terms}
                  categoryName={
                    hit.categoryId !== null ? categories.get(hit.categoryId) : undefined
                  }
                  timeZone={timeZone}
                />
              ))}
            </ul>
          ) : (
            // A page past the end, from an old link or a hand-edited address.
            <EmptyState icon={SearchX} title="Nothing on this page" />
          )}
          <nav
            aria-label="Pagination"
            className="flex flex-wrap items-center justify-between gap-3 text-sm"
          >
            <p className="text-muted-foreground">
              Page {page.page + 1} of {page.totalPages}
            </p>
            <div className="flex gap-2">
              <Button
                size="sm"
                variant="ghost"
                disabled={filters.page <= 1}
                onClick={() =>
                  onChange({ ...filters, page: Math.min(filters.page - 1, page.totalPages) })
                }
              >
                <ChevronLeft aria-hidden="true" className="size-4" />
                Previous
              </Button>
              <Button
                size="sm"
                variant="ghost"
                disabled={filters.page >= page.totalPages}
                onClick={() => onChange({ ...filters, page: filters.page + 1 })}
              >
                Next
                <ChevronRight aria-hidden="true" className="size-4" />
              </Button>
            </div>
          </nav>
        </>
      )}
    </div>
  );
}
