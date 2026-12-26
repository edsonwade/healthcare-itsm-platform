import { BookOpen, ChevronLeft, ChevronRight, FileInput, PlusCircle } from 'lucide-react';
import { useMemo, useState } from 'react';
import { Link, useSearchParams } from 'react-router';
import { EmptyState, ErrorState, LoadingSkeleton, PageHeader } from '@/components/common';
import { Button } from '@/components/ui/button';
import { useCanWrite, useCategories, useTags, useUserTimeZone } from '@/features/tickets/api';
import { primaryLinkClass, textLinkClass } from '@/features/tickets/components/linkStyles';
import { formatDateTime } from '@/features/tickets/format';
import type { Category, PageResponse, Tag } from '@/features/tickets/types';
import { isApiError } from '@/lib/api/apiError';
import { tr } from '@/lib/i18n';
import { useArticles } from '../api';
import { ArticleFiltersBar } from '../components/ArticleFiltersBar';
import { ArticleStatusBadge } from '../components/ArticleStatusBadge';
import { CreateFromTicketDialog } from '../components/CreateFromTicketDialog';
import { DEFAULT_FILTERS, filtersToParams, hasActiveFilters, parseFilters } from '../schemas';
import type { ArticleFilters, ArticleSummary } from '../types';

/** Knowledge base (Doc §3.13): full-text search and filters, all kept in the URL. */
export function ArticleListPage() {
  const [params, setParams] = useSearchParams();
  const filters = useMemo(() => parseFilters(params), [params]);
  const query = useArticles(filters);
  const categories = useCategories();
  const tags = useTags();
  const canWrite = useCanWrite();
  const [choosingTicket, setChoosingTicket] = useState(false);
  const changeFilters = (next: ArticleFilters) => setParams(filtersToParams(next));

  return (
    <div className="flex flex-col gap-6 pt-3">
      <PageHeader
        title="Knowledge base"
        description="What past tickets taught you, ready to find again."
        actions={
          canWrite ? (
            <>
              <Button size="sm" className="h-9 px-4" onClick={() => setChoosingTicket(true)}>
                <FileInput aria-hidden="true" className="size-4" />
                Create from ticket
              </Button>
              <Link to="/knowledge/new" className={primaryLinkClass}>
                <PlusCircle aria-hidden="true" className="size-4" />
                {tr('New article')}
              </Link>
            </>
          ) : undefined
        }
      />
      <ArticleFiltersBar
        filters={filters}
        categories={categories.data}
        tags={tags.data}
        onChange={changeFilters}
      />
      {query.isPending ? (
        <LoadingSkeleton rows={5} label="Loading articles…" />
      ) : query.isError ? (
        <ErrorState
          title="Could not load the articles"
          description={
            isApiError(query.error) ? (query.error.detail ?? query.error.title) : 'Try again.'
          }
          onRetry={() => void query.refetch()}
        />
      ) : (
        <Results
          page={query.data}
          filters={filters}
          canWrite={canWrite}
          categories={categories.data}
          tags={tags.data}
          onChange={changeFilters}
        />
      )}
      {choosingTicket ? <CreateFromTicketDialog onCancel={() => setChoosingTicket(false)} /> : null}
    </div>
  );
}

type ResultsProps = {
  page: PageResponse<ArticleSummary>;
  filters: ArticleFilters;
  canWrite: boolean;
  categories: readonly Category[] | undefined;
  tags: readonly Tag[] | undefined;
  onChange: (next: ArticleFilters) => void;
};

function Results({ page, filters, canWrite, categories, tags, onChange }: ResultsProps) {
  const timeZone = useUserTimeZone();

  if (page.totalElements === 0) {
    return hasActiveFilters(filters) ? (
      <EmptyState
        icon={BookOpen}
        title="No articles match"
        description="Try fewer words, or clear the filters."
        action={
          <Button size="sm" onClick={() => onChange({ ...DEFAULT_FILTERS, sort: filters.sort })}>
            Clear search and filters
          </Button>
        }
      />
    ) : (
      <EmptyState
        icon={BookOpen}
        title="No articles yet"
        description={
          canWrite
            ? 'Write the first one, or create it from a resolved ticket.'
            : 'Articles appear here once someone writes them.'
        }
      />
    );
  }

  return (
    <>
      {page.content.length > 0 ? (
        <ul aria-label="Articles" className="flex flex-col gap-3">
          {page.content.map((article) => (
            <li key={article.id} className="glass-panel flex flex-col gap-2 p-4">
              <div className="flex flex-wrap items-center gap-x-3 gap-y-1">
                <h2 className="min-w-0 break-words text-base">
                  <Link to={`/knowledge/${article.id}`} className={textLinkClass}>
                    {article.title}
                  </Link>
                </h2>
                <ArticleStatusBadge status={article.status} />
              </div>
              {article.summary !== null ? (
                <p className="line-clamp-2 break-words text-sm">{article.summary}</p>
              ) : null}
              <p className="text-xs text-muted-foreground">
                {[
                  categories?.find((category) => category.id === article.categoryId)?.name,
                  ...article.tagIds.map((id) => tags?.find((tag) => tag.id === id)?.name),
                ]
                  .filter((name) => name !== undefined)
                  .map((name) => `${name} · `)
                  .join('')}
                Updated{' '}
                <time dateTime={article.updatedAt}>
                  {formatDateTime(article.updatedAt, timeZone)}
                </time>{' '}
                by {article.updatedBy}
              </p>
            </li>
          ))}
        </ul>
      ) : (
        // A page past the end, from an old link or a hand-edited address.
        <EmptyState icon={BookOpen} title="Nothing on this page" />
      )}
      <nav
        aria-label="Pagination"
        className="flex flex-wrap items-center justify-between gap-3 text-sm"
      >
        <p className="text-muted-foreground" aria-live="polite">
          Page {page.page + 1} of {page.totalPages} · {page.totalElements}{' '}
          {page.totalElements === 1 ? 'article' : 'articles'}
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
  );
}
