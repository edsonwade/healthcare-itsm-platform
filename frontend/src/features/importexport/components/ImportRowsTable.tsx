import type { ColumnDef } from '@tanstack/react-table';
import { ChevronLeft, ChevronRight } from 'lucide-react';
import { useState } from 'react';
import { Link } from 'react-router';
import { DataTable } from '@/components/common';
import { Button } from '@/components/ui/button';
import { SelectField } from '@/features/tickets/components/fields';
import { textLinkClass } from '@/features/tickets/components/linkStyles';
import { tr } from '@/lib/i18n';
import { errorText, useImportRows } from '../api';
import { changesText, KIND_LABELS, OUTCOME_LABELS, type RowFilter } from '../rules';
import type { ImportRow } from '../types';

const columns: ColumnDef<ImportRow>[] = [
  { id: 'line', header: 'Line', cell: ({ row }) => row.original.line },
  {
    id: 'reference',
    header: 'Reference',
    cell: ({ row: { original } }) =>
      original.ticketId !== null ? (
        <Link to={`/tickets/${original.ticketId}`} className={`${textLinkClass} font-mono`}>
          {original.easyVistaReference}
        </Link>
      ) : (
        <span className="font-mono">{original.easyVistaReference ?? '—'}</span>
      ),
  },
  {
    id: 'subject',
    header: 'Subject',
    cell: ({ row }) => <span className="line-clamp-2 min-w-48">{row.original.subject ?? '—'}</span>,
  },
  {
    id: 'result',
    header: 'Result',
    cell: ({ row: { original } }) => (
      <span className="whitespace-nowrap">
        {original.status === 'VALID' && original.kind !== null
          ? tr(KIND_LABELS[original.kind])
          : tr(OUTCOME_LABELS[original.status])}
      </span>
    ),
  },
  {
    id: 'details',
    header: 'Details',
    cell: ({ row: { original } }) => {
      const lines = [changesText(original), ...original.messages].filter((text) => text !== null);
      return lines.length === 0 ? (
        '—'
      ) : (
        <ul className="flex min-w-64 flex-col gap-1">
          {lines.map((text) => (
            <li key={text}>{text}</li>
          ))}
        </ul>
      );
    },
  },
];

export type ImportRowsTableProps = {
  jobId: string;
  filters: readonly RowFilter[];
  /** One of the filters' values. */
  initialFilter: string;
};

/** The rows of the file with what each one does, or did, and everything that is wrong with it. */
export function ImportRowsTable({ jobId, filters, initialFilter }: ImportRowsTableProps) {
  const [filter, setFilter] = useState(initialFilter);
  const [page, setPage] = useState(0);
  const query = useImportRows(jobId, filter, page);
  const data = query.data;

  return (
    <section aria-label="Rows of the file" className="flex flex-col gap-3">
      <div className="w-48">
        <SelectField
          label="Show"
          value={filter}
          onChange={(event) => {
            setFilter(event.target.value);
            setPage(0);
          }}
        >
          {filters.map(({ value, label }) => (
            <option key={value} value={value}>
              {tr(label)}
            </option>
          ))}
        </SelectField>
      </div>
      <DataTable
        caption="Rows"
        captionHidden
        columns={columns}
        data={data?.content ?? []}
        getRowId={(row) => String(row.line)}
        enableSorting={false}
        isLoading={query.isPending}
        {...(query.isError
          ? { error: errorText(query.error), onRetry: () => void query.refetch() }
          : {})}
        emptyTitle="No rows to show"
        emptyDescription="No row of the file matches this choice."
      />
      {data !== undefined && data.totalPages > 1 ? (
        <nav
          aria-label="Pages of rows"
          className="flex flex-wrap items-center justify-between gap-3 text-sm"
        >
          <p className="text-muted-foreground" aria-live="polite">
            Page {data.page + 1} of {data.totalPages} · {data.totalElements.toLocaleString('en')}{' '}
            rows
          </p>
          <div className="flex gap-2">
            <Button
              size="sm"
              variant="ghost"
              disabled={page === 0}
              onClick={() => setPage(page - 1)}
            >
              <ChevronLeft aria-hidden="true" className="size-4" />
              Previous
            </Button>
            <Button
              size="sm"
              variant="ghost"
              disabled={page + 1 >= data.totalPages}
              onClick={() => setPage(page + 1)}
            >
              Next
              <ChevronRight aria-hidden="true" className="size-4" />
            </Button>
          </div>
        </nav>
      ) : null}
    </section>
  );
}
