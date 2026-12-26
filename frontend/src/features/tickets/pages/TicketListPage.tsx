import type { ColumnDef } from '@tanstack/react-table';
import { ChevronLeft, ChevronRight, PlusCircle } from 'lucide-react';
import { useMemo, useState } from 'react';
import { Link, useSearchParams } from 'react-router';
import { DataTable, PageHeader, PriorityBadge, StatusBadge } from '@/components/common';
import { Button } from '@/components/ui/button';
import { isApiError } from '@/lib/api/apiError';
import { categoryNames, useCanWrite, useCategories, useTickets, useUserTimeZone } from '../api';
import { FavoriteButton } from '../components/FavoriteButton';
import { TicketFiltersBar } from '../components/TicketFiltersBar';
import { TicketPanel } from '../components/TicketPanel';
import { formatDateTime } from '../format';
import { useT } from '@/lib/i18n';
import {
  DEFAULT_FILTERS,
  hasActiveFilters,
  listFiltersToParams,
  parseListFilters,
} from '../schemas';
import type { SortDirection, TicketListFilters, TicketSortField, TicketSummary } from '../types';
import { primaryLinkClass, textLinkClass as linkClass } from '../components/linkStyles';

const SORT_FIELD_LABELS: Record<TicketSortField, string> = {
  receivedAt: 'Received',
  updatedAt: 'Updated',
  priorityCode: 'Priority',
  status: 'Status',
  subject: 'Subject',
  easyvistaReference: 'Reference',
};

const DIRECTION_LABELS: Record<SortDirection, string> = {
  desc: 'Newest first',
  asc: 'Oldest first',
};

/**
 * Only what tells tickets apart: everything else, EasyVista columns included, is in the panel
 * that the subject opens.
 */
function columns(
  t: (text: string) => string,
  timeZone: string,
  onSelect: (id: string) => void,
): ColumnDef<TicketSummary>[] {
  return [
    {
      id: 'favorite',
      header: () => <span className="sr-only">{t('Favorite')}</span>,
      cell: ({ row }) => (
        <FavoriteButton
          ticketId={row.original.id}
          reference={row.original.easyVistaReference}
          favorite={row.original.favorite}
        />
      ),
    },
    {
      id: 'subject',
      header: t('Subject'),
      cell: ({ row }) => (
        <div className="flex min-w-56 flex-col items-start gap-1">
          <button
            type="button"
            onClick={() => onSelect(row.original.id)}
            className="rounded-sm text-left text-base font-medium hover:underline focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring"
          >
            {row.original.subject}
          </button>
          <span className="text-muted-foreground">
            <Link to={`/tickets/${row.original.id}`} className={`${linkClass} font-mono`}>
              {row.original.easyVistaReference}
            </Link>
            {row.original.requesterName ? ` · ${row.original.requesterName}` : null}
          </span>
        </div>
      ),
    },
    {
      id: 'status',
      header: t('Status'),
      cell: ({ row }) => <StatusBadge status={row.original.status} />,
    },
    {
      id: 'priority',
      header: t('Priority'),
      cell: ({ row }) => <PriorityBadge priority={row.original.priorityCode} />,
    },
    {
      id: 'receivedAt',
      header: t('Received'),
      cell: ({ row }) => (
        <time dateTime={row.original.receivedAt} className="whitespace-nowrap">
          {formatDateTime(row.original.receivedAt, timeZone)}
        </time>
      ),
    },
  ];
}

/** Ticket list (Doc §3.2): server-side filters, sort and pages, all kept in the URL. */
export function TicketListPage() {
  const [params, setParams] = useSearchParams();
  const filters = useMemo(() => parseListFilters(params), [params]);
  const query = useTickets(filters);
  const categories = useCategories();
  const timeZone = useUserTimeZone();
  const canWrite = useCanWrite();

  const names = useMemo(() => categoryNames(categories.data), [categories.data]);
  const t = useT();
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const tableColumns = useMemo(() => columns(t, timeZone, setSelectedId), [t, timeZone]);
  const selected = query.data?.content.find((ticket) => ticket.id === selectedId);
  const selectedCategory =
    selected === undefined
      ? undefined
      : (names.get(selected.subcategoryId ?? '') ?? names.get(selected.categoryId ?? ''));

  const changeFilters = (next: TicketListFilters) => setParams(listFiltersToParams(next));
  const page = query.data;
  const filtered = hasActiveFilters(filters);

  const registerAction = canWrite ? (
    <Link to="/tickets/new" className={primaryLinkClass}>
      <PlusCircle aria-hidden="true" className="size-4" />
      {t('Register ticket')}
    </Link>
  ) : null;

  return (
    <div className="flex flex-col gap-6 pt-3">
      <PageHeader
        title="Tickets"
        description={t('Every ticket you track.')}
        actions={registerAction}
      />
      <TicketFiltersBar filters={filters} categories={categories.data} onChange={changeFilters} />

      <div className="flex items-center gap-3 text-sm">
        <label htmlFor="ticket-sort-field" className="text-muted-foreground">
          {t('Sort by')}
        </label>
        <select
          id="ticket-sort-field"
          value={filters.sort}
          onChange={(e) =>
            changeFilters({ ...filters, sort: e.target.value as TicketSortField, page: 1 })
          }
          className="rounded-md border border-border bg-card px-2.5 py-1.5 text-sm text-foreground focus:outline-none focus:ring-2 focus:ring-ring"
        >
          {Object.entries(SORT_FIELD_LABELS).map(([value, label]) => (
            <option key={value} value={value}>
              {t(label)}
            </option>
          ))}
        </select>

        <select
          id="ticket-sort-direction"
          aria-label={t('Sort direction')}
          value={filters.direction}
          onChange={(e) =>
            changeFilters({ ...filters, direction: e.target.value as SortDirection, page: 1 })
          }
          className="rounded-md border border-border bg-card px-2.5 py-1.5 text-sm text-foreground focus:outline-none focus:ring-2 focus:ring-ring"
        >
          {Object.entries(DIRECTION_LABELS).map(([value, label]) => (
            <option key={value} value={value}>
              {t(label)}
            </option>
          ))}
        </select>
      </div>

      <div className="flex flex-col items-start gap-6 xl:flex-row">
        <div className="w-full min-w-0 flex-1">
          <DataTable
            caption="Tickets"
            captionHidden
            columns={tableColumns}
            data={page?.content ?? []}
            getRowId={(row) => row.id}
            enableSorting={false}
            isLoading={query.isPending}
            {...(query.isError
              ? {
                  error: isApiError(query.error)
                    ? (query.error.detail ?? query.error.title)
                    : t('The tickets could not be loaded.'),
                  onRetry: () => void query.refetch(),
                }
              : {})}
            emptyTitle={t(filtered ? 'No tickets match these filters' : 'No tickets yet')}
            emptyDescription={t(
              filtered
                ? 'Change or clear the filters to see more tickets.'
                : 'Register the first ticket you received from EasyVista.',
            )}
            emptyAction={
              filtered ? (
                <Button
                  variant="secondary"
                  size="sm"
                  onClick={() =>
                    changeFilters({
                      ...DEFAULT_FILTERS,
                      sort: filters.sort,
                      direction: filters.direction,
                    })
                  }
                >
                  {t('Clear filters')}
                </Button>
              ) : (
                (registerAction ?? undefined)
              )
            }
          />
        </div>
        {selected ? (
          <TicketPanel
            ticket={selected}
            category={selectedCategory}
            received={formatDateTime(selected.receivedAt, timeZone)}
            onClose={() => setSelectedId(null)}
          />
        ) : null}
      </div>

      {page !== undefined && page.totalElements > 0 ? (
        <nav
          aria-label={t('Pagination')}
          className="flex flex-wrap items-center justify-between gap-3 text-sm"
        >
          <p className="text-muted-foreground" aria-live="polite">
            {t('Page')} {page.page + 1} {t('of')} {Math.max(1, page.totalPages)} ·{' '}
            {page.totalElements} {t(page.totalElements === 1 ? 'ticket' : 'tickets')}
          </p>
          <div className="flex gap-2">
            <Button
              size="sm"
              variant="ghost"
              disabled={filters.page <= 1}
              onClick={() => changeFilters({ ...filters, page: filters.page - 1 })}
            >
              <ChevronLeft aria-hidden="true" className="size-4" />
              {t('Previous')}
            </Button>
            <Button
              size="sm"
              variant="ghost"
              disabled={filters.page >= page.totalPages}
              onClick={() => changeFilters({ ...filters, page: filters.page + 1 })}
            >
              {t('Next')}
              <ChevronRight aria-hidden="true" className="size-4" />
            </Button>
          </div>
        </nav>
      ) : null}
    </div>
  );
}
