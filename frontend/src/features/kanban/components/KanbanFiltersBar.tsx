import { Search, X, type LucideIcon } from 'lucide-react';
import { useId, useState, type FormEvent, type ReactNode } from 'react';
import { PRIORITY_META, TICKET_STATUS_META } from '@/components/common';
import { Button } from '@/components/ui/button';
import { PRIORITY_CODES, SEARCH_MAX } from '@/features/tickets/schemas';
import { tr } from '@/lib/i18n';
import { cn } from '@/lib/utils';
import { BOARD_STATUSES } from '../lifecycle';
import { DEFAULT_KANBAN_FILTERS, hasActiveKanbanFilters, KANBAN_SORTS } from '../schemas';
import type { KanbanFilters, KanbanSort } from '../types';

export type KanbanFiltersBarProps = {
  filters: KanbanFilters;
  /** Every change goes to the URL. */
  onChange: (next: KanbanFilters) => void;
};

const inputClass =
  'h-9 rounded-md border border-input bg-background px-2 text-sm text-foreground ' +
  'focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring';

const labelClass = 'text-xs font-medium text-muted-foreground';

type FilterChipProps = {
  icon: LucideIcon;
  checked: boolean;
  checkedClass: string;
  onToggle: () => void;
  children: ReactNode;
};

function FilterChip({ icon: Icon, checked, checkedClass, onToggle, children }: FilterChipProps) {
  return (
    <label
      className={cn(
        'inline-flex cursor-pointer items-center gap-1.5 rounded-full border px-2.5 py-1 text-xs font-medium',
        'has-[:focus-visible]:ring-2 has-[:focus-visible]:ring-ring',
        checked ? checkedClass : 'border-border text-muted-foreground',
      )}
    >
      <input type="checkbox" className="sr-only" checked={checked} onChange={onToggle} />
      <Icon aria-hidden="true" className="size-3.5" />
      <span>{children}</span>
    </label>
  );
}

/** `list` with `value` switched on or off, in the canonical order. */
const toggle = <T,>(list: readonly T[], value: T, order: readonly T[]): T[] =>
  order.filter((item) => (item === value ? !list.includes(item) : list.includes(item)));

/** Inline search, order, priority and column filters of the board. */
export function KanbanFiltersBar({ filters, onChange }: KanbanFiltersBarProps) {
  const id = useId();
  const [search, setSearch] = useState(filters.q);
  const [lastQ, setLastQ] = useState(filters.q);
  // Keep the box in step when the URL changes from elsewhere (back button, clear filters).
  if (filters.q !== lastQ) {
    setLastQ(filters.q);
    setSearch(filters.q);
  }

  const submitSearch = (event: FormEvent) => {
    event.preventDefault();
    onChange({ ...filters, q: search.trim().slice(0, SEARCH_MAX) });
  };

  return (
    <section aria-label={tr('Board filters')} className="glass-panel flex flex-col gap-3 p-3">
      <div className="flex flex-wrap items-end gap-4">
        <form
          role="search"
          aria-label={tr('Filter the board')}
          onSubmit={submitSearch}
          className="flex min-w-0 max-w-full flex-wrap items-end gap-2"
        >
          <div className="flex min-w-0 flex-col gap-1">
            <label htmlFor={`${id}-q`} className={labelClass}>
              {tr('Search the board')}
            </label>
            <input
              id={`${id}-q`}
              type="search"
              maxLength={SEARCH_MAX}
              placeholder={tr('Reference or subject')}
              className={cn(inputClass, 'w-64 max-w-full')}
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
          <label htmlFor={`${id}-sort`} className={labelClass}>
            {tr('Order cards by')}
          </label>
          <select
            id={`${id}-sort`}
            className={inputClass}
            value={filters.sort}
            onChange={(event) => onChange({ ...filters, sort: event.target.value as KanbanSort })}
          >
            {KANBAN_SORTS.map(({ value, label }) => (
              <option key={value} value={value}>
                {tr(label)}
              </option>
            ))}
          </select>
        </div>
      </div>

      <div className="flex flex-wrap items-start gap-6">
        <fieldset>
          <legend className={cn(labelClass, 'mb-1')}>{tr('Priority')}</legend>
          <div className="flex flex-wrap gap-2">
            {PRIORITY_CODES.map((code) => (
              <FilterChip
                key={code}
                icon={PRIORITY_META[code].icon}
                checked={filters.priorities.includes(code)}
                checkedClass={PRIORITY_META[code].className}
                onToggle={() =>
                  onChange({
                    ...filters,
                    priorities: toggle(filters.priorities, code, PRIORITY_CODES),
                  })
                }
              >
                <span className="font-mono">{code}</span> {tr(PRIORITY_META[code].label)}
              </FilterChip>
            ))}
          </div>
        </fieldset>
        <fieldset>
          <legend className={cn(labelClass, 'mb-1')}>{tr('Status')}</legend>
          <div className="flex flex-wrap gap-2">
            {BOARD_STATUSES.map((status) => (
              <FilterChip
                key={status}
                icon={TICKET_STATUS_META[status].icon}
                checked={filters.statuses.includes(status)}
                checkedClass={TICKET_STATUS_META[status].className}
                onToggle={() =>
                  onChange({
                    ...filters,
                    statuses: toggle(filters.statuses, status, BOARD_STATUSES),
                  })
                }
              >
                {tr(TICKET_STATUS_META[status].label)}
              </FilterChip>
            ))}
          </div>
        </fieldset>
        {hasActiveKanbanFilters(filters) ? (
          <Button
            variant="ghost"
            size="sm"
            className="self-end"
            onClick={() => onChange({ ...DEFAULT_KANBAN_FILTERS, sort: filters.sort })}
          >
            <X aria-hidden="true" className="size-4" />
            Clear filters
          </Button>
        ) : null}
      </div>
    </section>
  );
}
