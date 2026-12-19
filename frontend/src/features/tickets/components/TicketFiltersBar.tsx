import { Search, X } from 'lucide-react';
import { useId, useState, type FormEvent } from 'react';
import {
  PRIORITY_META,
  TICKET_STATUS_META,
  type PriorityCode,
  type TicketStatus,
} from '@/components/common';
import { Button } from '@/components/ui/button';
import { cn } from '@/lib/utils';
import {
  DEFAULT_FILTERS,
  hasActiveFilters,
  PRIORITY_CODES,
  SEARCH_MAX,
  SORT_FIELDS,
  TICKET_STATUSES,
} from '../schemas';
import type { Category, SortDirection, TicketListFilters, TicketSortField } from '../types';

export type TicketFiltersBarProps = {
  filters: TicketListFilters;
  categories: readonly Category[] | undefined;
  /** Every change goes to the URL; it resets to the first page. */
  onChange: (next: TicketListFilters) => void;
};

const inputClass =
  'h-9 rounded-md border border-input bg-background px-2 text-sm text-foreground ' +
  'focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring';

const chipClass = (checked: boolean, active: string) =>
  cn(
    'inline-flex cursor-pointer items-center gap-1.5 rounded-full border px-2.5 py-1 text-xs font-medium',
    'has-[:focus-visible]:ring-2 has-[:focus-visible]:ring-ring',
    checked ? active : 'border-border text-muted-foreground',
  );

function toggle<T extends string>(
  list: readonly T[],
  value: T,
  on: boolean,
  order: readonly T[],
): T[] {
  const wanted = new Set(list);
  if (on) wanted.add(value);
  else wanted.delete(value);
  return order.filter((item) => wanted.has(item));
}

/** Search, status, priority, category, archived/favorites and sort filters for the ticket list. */
export function TicketFiltersBar({ filters, categories, onChange }: TicketFiltersBarProps) {
  const id = useId();
  const [search, setSearch] = useState(filters.q);
  const [lastQ, setLastQ] = useState(filters.q);
  // Keep the box in step when the URL changes from elsewhere (back button, clear filters).
  if (filters.q !== lastQ) {
    setLastQ(filters.q);
    setSearch(filters.q);
  }

  const change = (patch: Partial<TicketListFilters>) => onChange({ ...filters, ...patch, page: 1 });

  const submitSearch = (event: FormEvent) => {
    event.preventDefault();
    change({ q: search.trim().slice(0, SEARCH_MAX) });
  };

  return (
    <section aria-label="Filters" className="glass-panel flex flex-col gap-3 p-4">
      <div className="flex flex-wrap items-end gap-4">
        <form
          role="search"
          aria-label="Filter tickets"
          onSubmit={submitSearch}
          className="flex items-end gap-2"
        >
          <div className="flex flex-col gap-1">
            <label htmlFor={`${id}-q`} className="text-xs font-medium text-muted-foreground">
              Search
            </label>
            <input
              id={`${id}-q`}
              type="search"
              maxLength={SEARCH_MAX}
              placeholder="Reference or subject"
              className={cn(inputClass, 'w-64')}
              value={search}
              onChange={(event) => setSearch(event.target.value)}
            />
          </div>
          <Button type="submit" size="sm" variant="secondary">
            <Search aria-hidden="true" className="size-4" />
            Search
          </Button>
        </form>

        <div className="flex flex-col gap-1">
          <label htmlFor={`${id}-category`} className="text-xs font-medium text-muted-foreground">
            Category
          </label>
          <select
            id={`${id}-category`}
            className={inputClass}
            value={filters.categoryId ?? ''}
            onChange={(event) => change({ categoryId: event.target.value || null })}
          >
            <option value="">All categories</option>
            {(categories ?? []).map((category) => (
              <option key={category.id} value={category.id}>
                {category.name}
              </option>
            ))}
          </select>
        </div>

        <div className="flex flex-col gap-1">
          <label htmlFor={`${id}-sort`} className="text-xs font-medium text-muted-foreground">
            Sort by
          </label>
          <div className="flex gap-1">
            <select
              id={`${id}-sort`}
              className={inputClass}
              value={filters.sort}
              onChange={(event) => change({ sort: event.target.value as TicketSortField })}
            >
              {SORT_FIELDS.map((field) => (
                <option key={field.value} value={field.value}>
                  {field.label}
                </option>
              ))}
            </select>
            <select
              aria-label="Sort direction"
              className={inputClass}
              value={filters.direction}
              onChange={(event) => change({ direction: event.target.value as SortDirection })}
            >
              <option value="desc">Descending</option>
              <option value="asc">Ascending</option>
            </select>
          </div>
        </div>

        <div className="flex flex-col gap-1 text-sm">
          <label className="inline-flex items-center gap-2">
            <input
              type="checkbox"
              checked={filters.favorites}
              onChange={(event) => change({ favorites: event.target.checked })}
            />
            Favorites only
          </label>
          <label className="inline-flex items-center gap-2">
            <input
              type="checkbox"
              checked={filters.includeArchived}
              onChange={(event) => change({ includeArchived: event.target.checked })}
            />
            Include archived
          </label>
        </div>
      </div>

      <div className="flex flex-wrap items-start gap-6">
        <fieldset className="flex flex-col gap-1">
          <legend className="mb-1 text-xs font-medium text-muted-foreground">Status</legend>
          <div className="flex flex-wrap gap-2">
            {TICKET_STATUSES.map((status: TicketStatus) => {
              const meta = TICKET_STATUS_META[status];
              const Icon = meta.icon;
              const checked = filters.statuses.includes(status);
              return (
                <label key={status} className={chipClass(checked, meta.className)}>
                  <input
                    type="checkbox"
                    className="sr-only"
                    checked={checked}
                    onChange={(event) =>
                      change({
                        statuses: toggle(
                          filters.statuses,
                          status,
                          event.target.checked,
                          TICKET_STATUSES,
                        ),
                      })
                    }
                  />
                  <Icon aria-hidden="true" className="size-3.5" />
                  {meta.label}
                </label>
              );
            })}
          </div>
        </fieldset>

        <fieldset className="flex flex-col gap-1">
          <legend className="mb-1 text-xs font-medium text-muted-foreground">Priority</legend>
          <div className="flex flex-wrap gap-2">
            {PRIORITY_CODES.map((code: PriorityCode) => {
              const meta = PRIORITY_META[code];
              const Icon = meta.icon;
              const checked = filters.priorities.includes(code);
              return (
                <label key={code} className={chipClass(checked, meta.className)}>
                  <input
                    type="checkbox"
                    className="sr-only"
                    checked={checked}
                    onChange={(event) =>
                      change({
                        priorities: toggle(
                          filters.priorities,
                          code,
                          event.target.checked,
                          PRIORITY_CODES,
                        ),
                      })
                    }
                  />
                  <Icon aria-hidden="true" className="size-3.5" />
                  <span>
                    <span className="font-mono">{code}</span> {meta.label}
                  </span>
                </label>
              );
            })}
          </div>
        </fieldset>

        {hasActiveFilters(filters) ? (
          <Button
            variant="ghost"
            size="sm"
            className="self-end"
            onClick={() =>
              onChange({ ...DEFAULT_FILTERS, sort: filters.sort, direction: filters.direction })
            }
          >
            <X aria-hidden="true" className="size-4" />
            Clear filters
          </Button>
        ) : null}
      </div>
    </section>
  );
}
