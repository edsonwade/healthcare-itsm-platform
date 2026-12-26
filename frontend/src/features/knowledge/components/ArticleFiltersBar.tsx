import { Search, X } from 'lucide-react';
import { useId, useState, type FormEvent, type ReactNode, type SelectHTMLAttributes } from 'react';
import { Button } from '@/components/ui/button';
import type { Category, Tag } from '@/features/tickets/types';
import { tr } from '@/lib/i18n';
import { cn } from '@/lib/utils';
import { DEFAULT_FILTERS, hasActiveFilters, SEARCH_MAX } from '../schemas';
import { ARTICLE_STATUS_META } from '../statusMeta';
import type { ArticleFilters, ArticleSort, ArticleStatus } from '../types';

export type ArticleFiltersBarProps = {
  filters: ArticleFilters;
  categories: readonly Category[] | undefined;
  tags: readonly Tag[] | undefined;
  /** Every change goes to the URL; it resets to the first page. */
  onChange: (next: ArticleFilters) => void;
};

const inputClass =
  'h-9 rounded-md border border-input bg-background px-2 text-sm text-foreground ' +
  'focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring';
const labelClass = 'text-xs font-medium text-muted-foreground';

type FilterSelectProps = SelectHTMLAttributes<HTMLSelectElement> & {
  label: string;
  children: ReactNode;
};

function FilterSelect({ label, children, ...props }: FilterSelectProps) {
  const id = useId();
  return (
    <div className="flex flex-col gap-1">
      <label htmlFor={id} className={labelClass}>
        {tr(label)}
      </label>
      <select id={id} className={inputClass} {...props}>
        {children}
      </select>
    </div>
  );
}

/** Full-text search, status, category, tag and sort for the article list. */
export function ArticleFiltersBar({ filters, categories, tags, onChange }: ArticleFiltersBarProps) {
  const id = useId();
  const [search, setSearch] = useState(filters.q);
  const [lastQ, setLastQ] = useState(filters.q);
  // Keep the box in step when the URL changes from elsewhere (back button, clear filters).
  if (filters.q !== lastQ) {
    setLastQ(filters.q);
    setSearch(filters.q);
  }

  const change = (patch: Partial<ArticleFilters>) => onChange({ ...filters, ...patch, page: 1 });

  const submitSearch = (event: FormEvent) => {
    event.preventDefault();
    change({ q: search.trim() });
  };

  return (
    <section aria-label="Filters" className="glass-panel flex flex-wrap items-start gap-4 p-4">
      <form
        role="search"
        aria-label="Search articles"
        onSubmit={submitSearch}
        className="flex min-w-0 max-w-full flex-col gap-1"
      >
        <label htmlFor={`${id}-q`} className={labelClass}>
          {tr('Search')}
        </label>
        <div className="flex gap-2">
          <input
            id={`${id}-q`}
            type="search"
            maxLength={SEARCH_MAX}
            aria-describedby={`${id}-hint`}
            className={cn(inputClass, 'w-72 min-w-0')}
            value={search}
            onChange={(event) => setSearch(event.target.value)}
          />
          <Button type="submit" size="sm">
            <Search aria-hidden="true" className="size-4" />
            Search
          </Button>
        </div>
        <p id={`${id}-hint`} className="max-w-sm text-xs text-muted-foreground">
          {tr(
            'Every word must match. Use "quotes" for a phrase, or between alternatives, -word to exclude.',
          )}
        </p>
      </form>

      <FilterSelect
        label="Status"
        value={filters.status ?? ''}
        onChange={(event) =>
          change({
            status: event.target.value === '' ? null : (event.target.value as ArticleStatus),
          })
        }
      >
        <option value="">{tr('Drafts and published')}</option>
        {(['DRAFT', 'PUBLISHED', 'ARCHIVED'] as const).map((status) => (
          <option key={status} value={status}>
            {tr(ARTICLE_STATUS_META[status].label)}
          </option>
        ))}
      </FilterSelect>

      <FilterSelect
        label="Category"
        value={filters.categoryId ?? ''}
        onChange={(event) => change({ categoryId: event.target.value || null })}
      >
        <option value="">{tr('All categories')}</option>
        {(categories ?? []).map((category) => (
          <option key={category.id} value={category.id}>
            {category.name}
          </option>
        ))}
      </FilterSelect>

      <FilterSelect
        label="Tag"
        value={filters.tagId ?? ''}
        onChange={(event) => change({ tagId: event.target.value || null })}
      >
        <option value="">{tr('All tags')}</option>
        {(tags ?? []).map((tag) => (
          <option key={tag.id} value={tag.id}>
            {tag.name}
          </option>
        ))}
      </FilterSelect>

      <FilterSelect
        label="Sort by"
        value={filters.sort}
        onChange={(event) => change({ sort: event.target.value as ArticleSort })}
      >
        {filters.q === '' ? (
          <option value="">{tr('Last updated')}</option>
        ) : (
          <>
            <option value="">{tr('Most relevant')}</option>
            <option value="updatedAt">{tr('Last updated')}</option>
          </>
        )}
        <option value="createdAt">{tr('Newest')}</option>
        <option value="publishedAt">{tr('Last published')}</option>
        <option value="title">{tr('Title')}</option>
      </FilterSelect>

      {hasActiveFilters(filters) ? (
        <Button
          variant="ghost"
          size="sm"
          className="mt-5"
          onClick={() => onChange({ ...DEFAULT_FILTERS, sort: filters.sort })}
        >
          <X aria-hidden="true" className="size-4" />
          Clear filters
        </Button>
      ) : null}
    </section>
  );
}
