import { Search, X } from 'lucide-react';
import { useId, useState, type FormEvent, type ReactNode, type SelectHTMLAttributes } from 'react';
import { PRIORITY_META, TICKET_STATUS_META } from '@/components/common';
import type { VisualMeta } from '@/components/common/statusMeta';
import { Button } from '@/components/ui/button';
import { categoryNames } from '@/features/tickets/api';
import { PRIORITY_CODES, TICKET_STATUSES } from '@/features/tickets/schemas';
import type { Category, Tag } from '@/features/tickets/types';
import { tr } from '@/lib/i18n';
import { cn } from '@/lib/utils';
import {
  clearFilters,
  hasActiveFilters,
  isRangeValid,
  parseDay,
  SEARCH_MAX,
  SEARCH_SOURCES,
  SORTS,
} from '../schemas';
import { SOURCE_META } from '../sourceMeta';
import type { SearchFilters, SearchSort } from '../types';

export type SearchFiltersBarProps = {
  filters: SearchFilters;
  categories: readonly Category[] | undefined;
  tags: readonly Tag[] | undefined;
  /** Every change goes to the URL; it resets to the first page. */
  onChange: (next: SearchFilters) => void;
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
    <div className="flex min-w-0 flex-col gap-1">
      <label htmlFor={id} className={labelClass}>
        {tr(label)}
      </label>
      <select id={id} className={cn(inputClass, 'max-w-full')} {...props}>
        {children}
      </select>
    </div>
  );
}

type DayFieldProps = {
  label: string;
  value: string | null;
  invalid: boolean;
  errorId: string;
  onChange: (day: string | null) => void;
};

/** Date box that keeps a year being typed to itself and reports only real days, or none. */
function DayField({ label, value, invalid, errorId, onChange }: DayFieldProps) {
  const id = useId();
  const [draft, setDraft] = useState(value ?? '');
  const [lastValue, setLastValue] = useState(value);
  if (value !== lastValue) {
    setLastValue(value);
    setDraft(value ?? '');
  }
  return (
    <div className="flex flex-col gap-1">
      <label htmlFor={id} className={labelClass}>
        {tr(label)}
      </label>
      <input
        id={id}
        type="date"
        className={inputClass}
        value={draft}
        aria-invalid={invalid}
        aria-describedby={invalid ? errorId : undefined}
        onChange={(event) => {
          const typed = event.target.value;
          setDraft(typed);
          if (typed === '' || parseDay(typed) !== null) onChange(parseDay(typed));
        }}
        onBlur={() => setDraft(value ?? '')}
      />
    </div>
  );
}

type ChipsProps<T extends string> = {
  legend: string;
  options: readonly T[];
  selected: readonly T[];
  meta: (option: T) => VisualMeta & { code?: string };
  onChange: (selected: T[]) => void;
};

function Chips<T extends string>({ legend, options, selected, meta, onChange }: ChipsProps<T>) {
  return (
    <fieldset className="flex min-w-0 flex-col gap-1">
      <legend className={cn(labelClass, 'mb-1')}>{tr(legend)}</legend>
      <div className="flex flex-wrap gap-2">
        {options.map((option) => {
          const { label, code, icon: Icon, className } = meta(option);
          const checked = selected.includes(option);
          return (
            <label
              key={option}
              className={cn(
                'inline-flex cursor-pointer items-center gap-1.5 rounded-full border px-2.5 py-1 text-xs font-medium',
                'has-[:focus-visible]:ring-2 has-[:focus-visible]:ring-ring',
                checked ? className : 'border-border text-muted-foreground',
              )}
            >
              <input
                type="checkbox"
                className="sr-only"
                checked={checked}
                onChange={() =>
                  onChange(options.filter((item) => selected.includes(item) !== (item === option)))
                }
              />
              <Icon aria-hidden="true" className="size-3.5" />
              <span>
                {code !== undefined ? <span className="font-mono">{code} </span> : null}
                {tr(label)}
              </span>
            </label>
          );
        })}
      </div>
    </fieldset>
  );
}

/** The search box and every filter of the advanced search. */
export function SearchFiltersBar({ filters, categories, tags, onChange }: SearchFiltersBarProps) {
  const id = useId();
  const [search, setSearch] = useState(filters.q);
  const [lastQ, setLastQ] = useState(filters.q);
  // Keep the box in step when the URL changes from elsewhere (top bar search, back button).
  if (filters.q !== lastQ) {
    setLastQ(filters.q);
    setSearch(filters.q);
  }
  const rangeInvalid = !isRangeValid(filters);
  const rangeErrorId = `${id}-range`;

  const change = (patch: Partial<SearchFilters>) => onChange({ ...filters, ...patch, page: 1 });

  const submitSearch = (event: FormEvent) => {
    event.preventDefault();
    change({ q: search.trim() });
  };

  return (
    <section aria-label="Search and filters" className="glass-panel flex flex-col gap-4 p-4">
      <form
        role="search"
        aria-label="Search everything"
        onSubmit={submitSearch}
        className="flex flex-col gap-1"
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
            className={cn(inputClass, 'w-full min-w-0 max-w-xl')}
            value={search}
            onChange={(event) => setSearch(event.target.value)}
          />
          <Button type="submit" size="sm" className="h-9">
            <Search aria-hidden="true" className="size-4" />
            Search
          </Button>
        </div>
        <p id={`${id}-hint`} className="text-xs text-muted-foreground">
          {tr(
            'Every word must match. Use "quotes" for a phrase, or between alternatives, -word to exclude.',
          )}
        </p>
      </form>

      <Chips
        legend="Search in"
        options={SEARCH_SOURCES}
        selected={filters.sources}
        meta={(source) => ({ ...SOURCE_META[source], label: SOURCE_META[source].plural })}
        onChange={(sources) => change({ sources })}
      />
      <Chips
        legend="Ticket status"
        options={TICKET_STATUSES}
        selected={filters.statuses}
        meta={(status) => TICKET_STATUS_META[status]}
        onChange={(statuses) => change({ statuses })}
      />
      <Chips
        legend="Priority"
        options={PRIORITY_CODES}
        selected={filters.priorities}
        meta={(code) => ({ ...PRIORITY_META[code], code })}
        onChange={(priorities) => change({ priorities })}
      />

      <div className="flex flex-wrap items-end gap-4">
        <FilterSelect
          label="Category"
          value={filters.categoryId ?? ''}
          onChange={(event) => change({ categoryId: event.target.value || null })}
        >
          <option value="">{tr('All categories')}</option>
          {[...categoryNames(categories)].map(([categoryId, name]) => (
            <option key={categoryId} value={categoryId}>
              {name}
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
        <DayField
          label="From"
          value={filters.from}
          invalid={rangeInvalid}
          errorId={rangeErrorId}
          onChange={(from) => change({ from })}
        />
        <DayField
          label="To"
          value={filters.to}
          invalid={rangeInvalid}
          errorId={rangeErrorId}
          onChange={(to) => change({ to })}
        />
        <FilterSelect
          label="Sort by"
          value={filters.sort}
          onChange={(event) => change({ sort: event.target.value as SearchSort })}
        >
          {SORTS.map((sort) => (
            <option key={sort.value} value={sort.value}>
              {tr(sort.label)}
            </option>
          ))}
        </FilterSelect>
        <label className="inline-flex h-9 items-center gap-2 text-sm">
          <input
            type="checkbox"
            checked={filters.includeArchived}
            onChange={(event) => change({ includeArchived: event.target.checked })}
          />
          {tr('Include archived')}
        </label>
        {hasActiveFilters(filters) ? (
          <Button
            variant="ghost"
            size="sm"
            className="h-9"
            onClick={() => onChange(clearFilters(filters))}
          >
            <X aria-hidden="true" className="size-4" />
            Clear filters
          </Button>
        ) : null}
      </div>
      {rangeInvalid ? (
        <p id={rangeErrorId} role="alert" className="text-sm text-destructive">
          {tr('The first day is after the last one. Change one of them to search.')}
        </p>
      ) : null}
    </section>
  );
}
