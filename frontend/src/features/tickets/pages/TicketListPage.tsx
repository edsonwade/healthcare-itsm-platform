import type { ColumnDef } from '@tanstack/react-table';
import { ChevronLeft, ChevronRight, PlusCircle } from 'lucide-react';
import { useMemo } from 'react';
import { Link, useSearchParams } from 'react-router';
import { DataTable, PageHeader, PriorityBadge, StatusBadge } from '@/components/common';
import { Button } from '@/components/ui/button';
import { isApiError } from '@/lib/api/apiError';
import { categoryNames, useCanWrite, useCategories, useTickets, useUserTimeZone } from '../api';
import { FavoriteButton } from '../components/FavoriteButton';
import { TicketFiltersBar } from '../components/TicketFiltersBar';
import { formatDateTime } from '../format';
import {
  DEFAULT_FILTERS,
  hasActiveFilters,
  listFiltersToParams,
  parseListFilters,
} from '../schemas';
import type { TicketListFilters, TicketSummary } from '../types';
import { primaryLinkClass, textLinkClass as linkClass } from '../components/linkStyles';

function columns(names: Map<string, string>, timeZone: string): ColumnDef<TicketSummary>[] {
  return [
    {
      id: 'favorite',
      header: () => <span className="sr-only">Favorite</span>,
      cell: ({ row }) => (
        <FavoriteButton
          ticketId={row.original.id}
          reference={row.original.easyVistaReference}
          favorite={row.original.favorite}
        />
      ),
    },
    {
      id: 'reference',
      header: 'Reference',
      cell: ({ row }) => (
        <Link to={`/tickets/${row.original.id}`} className={`${linkClass} font-mono`}>
          {row.original.easyVistaReference}
        </Link>
      ),
    },
    {
      id: 'subject',
      header: 'Subject',
      cell: ({ row }) => <span className="line-clamp-2 min-w-48">{row.original.subject}</span>,
    },
    {
      id: 'priority',
      header: 'Priority',
      cell: ({ row }) => <PriorityBadge priority={row.original.priorityCode} />,
    },
    {
      id: 'status',
      header: 'Status',
      cell: ({ row }) => <StatusBadge status={row.original.status} />,
    },
    {
      id: 'category',
      header: 'Category',
      cell: ({ row }) => {
        const { subcategoryId, categoryId } = row.original;
        const name =
          (subcategoryId !== null ? names.get(subcategoryId) : undefined) ??
          (categoryId !== null ? names.get(categoryId) : undefined);
        return name ?? <span className="text-muted-foreground">—</span>;
      },
    },
    {
      id: 'receivedAt',
      header: 'Received',
      cell: ({ row }) => (
        <time dateTime={row.original.receivedAt} className="whitespace-nowrap">
          {formatDateTime(row.original.receivedAt, timeZone)}
        </time>
      ),
    },
    {
      id: 'updatedAt',
      header: 'Updated',
      cell: ({ row }) => (
        <time dateTime={row.original.updatedAt} className="whitespace-nowrap">
          {formatDateTime(row.original.updatedAt, timeZone)}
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
  const tableColumns = useMemo(() => columns(names, timeZone), [names, timeZone]);

  const changeFilters = (next: TicketListFilters) => setParams(listFiltersToParams(next));
  const page = query.data;
  const filtered = hasActiveFilters(filters);

  const registerAction = canWrite ? (
    <Link to="/tickets/new" className={primaryLinkClass}>
      <PlusCircle aria-hidden="true" className="size-4" />
      Register ticket
    </Link>
  ) : null;

  return (
    <div className="flex flex-col gap-6 pt-3">
      <PageHeader
        title="Tickets"
        description="Every ticket you track, with filters kept in the address bar."
        actions={registerAction}
      />
      <TicketFiltersBar filters={filters} categories={categories.data} onChange={changeFilters} />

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
                : 'The tickets could not be loaded.',
              onRetry: () => void query.refetch(),
            }
          : {})}
        emptyTitle={filtered ? 'No tickets match these filters' : 'No tickets yet'}
        emptyDescription={
          filtered
            ? 'Change or clear the filters to see more tickets.'
            : 'Register the first ticket you received from EasyVista.'
        }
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
              Clear filters
            </Button>
          ) : (
            (registerAction ?? undefined)
          )
        }
      />

      {page !== undefined && page.totalElements > 0 ? (
        <nav
          aria-label="Pagination"
          className="flex flex-wrap items-center justify-between gap-3 text-sm"
        >
          <p className="text-muted-foreground" aria-live="polite">
            Page {page.page + 1} of {Math.max(1, page.totalPages)} · {page.totalElements}{' '}
            {page.totalElements === 1 ? 'ticket' : 'tickets'}
          </p>
          <div className="flex gap-2">
            <Button
              size="sm"
              variant="ghost"
              disabled={filters.page <= 1}
              onClick={() => changeFilters({ ...filters, page: filters.page - 1 })}
            >
              <ChevronLeft aria-hidden="true" className="size-4" />
              Previous
            </Button>
            <Button
              size="sm"
              variant="ghost"
              disabled={filters.page >= page.totalPages}
              onClick={() => changeFilters({ ...filters, page: filters.page + 1 })}
            >
              Next
              <ChevronRight aria-hidden="true" className="size-4" />
            </Button>
          </div>
        </nav>
      ) : null}
    </div>
  );
}
